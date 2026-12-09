package com.brewdeck.brewdeck_api.auth.reset;

import com.brewdeck.brewdeck_api.auth.User;
import com.brewdeck.brewdeck_api.auth.UserLocale;
import com.brewdeck.brewdeck_api.auth.UserRepository;
import com.brewdeck.brewdeck_api.auth.captcha.CaptchaService;
import com.brewdeck.brewdeck_api.auth.refresh.RefreshTokenService;
import com.brewdeck.brewdeck_api.common.ratelimit.RateLimitRule;
import com.brewdeck.brewdeck_api.common.ratelimit.RateLimiter;
import com.brewdeck.brewdeck_api.common.security.SecureTokens;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class PasswordResetService {

  private static final int TTL_MINUTES = 30;

  private final PasswordResetTokenRepository tokenRepository;
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final PasswordResetMailPort mailPort;
  private final RefreshTokenService refreshTokenService;
  private final RateLimiter rateLimiter;
  private final CaptchaService captchaService;

  public PasswordResetService(
      PasswordResetTokenRepository tokenRepository,
      UserRepository userRepository,
      PasswordEncoder passwordEncoder,
      PasswordResetMailPort mailPort,
      RefreshTokenService refreshTokenService,
      RateLimiter rateLimiter,
      CaptchaService captchaService) {
    this.tokenRepository = tokenRepository;
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.mailPort = mailPort;
    this.refreshTokenService = refreshTokenService;
    this.rateLimiter = rateLimiter;
    this.captchaService = captchaService;
  }

  @Transactional
  public void requestReset(ForgotPasswordRequest request) {
    // First, so reset-mail spam needs a browser challenge per attempt (ADR-025).
    captchaService.requireHuman(request.captchaToken());
    // Checked before the lookup so known and unknown emails are throttled alike (no enumeration).
    rateLimiter.requireAllowed(RateLimitRule.FORGOT_PASSWORD_EMAIL, request.email());
    Optional<User> maybeUser = userRepository.findByEmail(request.email());
    if (maybeUser.isEmpty()) {
      // No user enumeration: silently succeed for unknown emails.
      log.info("Password reset requested for unknown email; no-op");
      return;
    }
    User user = maybeUser.get();

    // Invalidate any outstanding unused tokens for this user.
    List<PasswordResetToken> outstanding =
        tokenRepository.findByUserIdAndUsedAtIsNull(user.getId());
    Instant now = Instant.now();
    outstanding.forEach(token -> token.setUsedAt(now));
    tokenRepository.saveAll(outstanding);

    String rawToken = SecureTokens.newToken();
    tokenRepository.save(
        PasswordResetToken.builder()
            .userId(user.getId())
            .tokenHash(SecureTokens.sha256Hex(rawToken))
            .expiresAt(now.plus(TTL_MINUTES, ChronoUnit.MINUTES))
            .createdAt(now)
            .build());

    mailPort.sendResetLink(user.getEmail(), rawToken, UserLocale.of(user));
    log.info("Password reset link issued for user id={}", user.getId());
  }

  @Transactional
  public void resetPassword(ResetPasswordRequest request) {
    PasswordResetToken token =
        tokenRepository
            .findByTokenHash(SecureTokens.sha256Hex(request.token()))
            .orElseThrow(() -> new InvalidResetTokenException("Unknown reset token"));

    if (token.getUsedAt() != null || token.getExpiresAt().isBefore(Instant.now())) {
      throw new InvalidResetTokenException("Reset token used or expired");
    }

    User user =
        userRepository
            .findById(token.getUserId())
            .orElseThrow(() -> new InvalidResetTokenException("Reset token has no user"));

    // Claimed before the password changes, so two requests with one link cannot both set it.
    if (tokenRepository.markUsedIfUnused(token.getId(), Instant.now()) == 0) {
      throw new InvalidResetTokenException("Reset token used or expired");
    }

    user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    user.revokeAccessTokens();
    userRepository.save(user);

    refreshTokenService.revokeAllForUser(user.getId());
    log.info("Password reset completed for user id={}", user.getId());
  }
}
