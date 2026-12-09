package com.brewdeck.brewdeck_api.auth.captcha;

import com.brewdeck.brewdeck_api.featureflag.FeatureFlagService;
import com.brewdeck.brewdeck_api.featureflag.FeatureKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Turnstile check for the anonymous auth forms (ADR-025), behind the {@code auth-turnstile} flag.
 * Callers run {@link #requireHuman} first, before rate limits or any other side effect, so a bot
 * without a token cannot even spend a victim's per-email rate-limit budget.
 */
@Service
@RequiredArgsConstructor
public class CaptchaService {

  private final FeatureFlagService featureFlagService;
  private final CaptchaVerifier verifier;
  private final CaptchaProperties properties;

  public boolean isEnabled() {
    return featureFlagService.isEnabled(FeatureKeys.TURNSTILE);
  }

  /** The public site key for the browser widget, or {@code null} when none is configured. */
  public String siteKey() {
    String siteKey = properties.siteKey();
    return siteKey == null || siteKey.isBlank() ? null : siteKey;
  }

  /**
   * Does nothing while the flag is off. With it on: a blank token is rejected, missing keys fail
   * closed, and the token must pass Turnstile.
   *
   * @throws CaptchaFailedException missing or rejected token
   * @throws CaptchaUnavailableException keys not configured or Turnstile unreachable
   */
  public void requireHuman(String captchaToken) {
    if (!isEnabled()) {
      return;
    }
    if (captchaToken == null || captchaToken.isBlank()) {
      throw new CaptchaFailedException();
    }
    if (!properties.hasKeys()) {
      throw new CaptchaUnavailableException("Turnstile keys are not configured");
    }
    if (!verifier.verify(captchaToken)) {
      throw new CaptchaFailedException();
    }
  }
}
