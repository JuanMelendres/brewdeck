package com.brewdeck.brewdeck_api.auth;

import com.brewdeck.brewdeck_api.auth.refresh.RefreshTokenCookies;
import com.brewdeck.brewdeck_api.common.web.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Registration, login, and current-user lookup")
public class AuthController {

  /** Same text for new and existing emails, so the response does not reveal which it was. */
  private static final String REGISTER_MESSAGE =
      "Check your email to finish creating your account.";

  private final AuthService authService;
  private final RefreshTokenCookies refreshTokenCookies;

  @GetMapping("/registration")
  @Operation(
      summary = "Whether sign-up is open",
      description =
          "Public, for the sign-in and sign-up pages before a session exists. While closed,"
              + " POST /api/auth/register answers 404.")
  public RegistrationStatusResponse registration() {
    return new RegistrationStatusResponse(authService.isRegistrationOpen());
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @Operation(
      summary = "Register a new account",
      description =
          "Always 202 with the same body, whether or not the email is registered (no account"
              + " enumeration). A new address gets a verification email; an existing one gets a"
              + " notice to log in or reset the password. No session is created: the user logs in"
              + " afterwards.")
  public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
    authService.register(request);
    return new MessageResponse(REGISTER_MESSAGE);
  }

  @PostMapping("/login")
  @Operation(
      summary = "Log in and receive a bearer token",
      description = "Returns the access token; the refresh token is set as an httpOnly cookie.")
  public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
    return withRefreshCookie(HttpStatus.OK, authService.login(request));
  }

  @GetMapping("/me")
  @Operation(summary = "Get the currently authenticated user")
  public ResponseEntity<UserResponse> me(Principal principal) {
    return ResponseEntity.ok(authService.me(principal.getName()));
  }

  @PatchMapping("/me")
  @Operation(summary = "Update the authenticated user's profile")
  public ResponseEntity<UserResponse> updateProfile(
      Principal principal, @Valid @RequestBody UpdateProfileRequest request) {
    return ResponseEntity.ok(authService.updateProfile(principal.getName(), request));
  }

  @PutMapping("/me/theme")
  @Operation(
      summary = "Set the authenticated user's light/dark theme",
      description =
          "Separate from PATCH /me so a theme-only update never touches the display name.")
  public ResponseEntity<UserResponse> updateTheme(
      Principal principal, @Valid @RequestBody UpdateThemeRequest request) {
    return ResponseEntity.ok(authService.updateTheme(principal.getName(), request));
  }

  @PutMapping("/me/language")
  @Operation(
      summary = "Set the authenticated user's UI language",
      description =
          "Separate from PATCH /me so a language-only update never touches the display name.")
  public ResponseEntity<UserResponse> updateLanguage(
      Principal principal, @Valid @RequestBody UpdateLanguageRequest request) {
    return ResponseEntity.ok(authService.updateLanguage(principal.getName(), request));
  }

  @PostMapping("/change-password")
  @Operation(
      summary = "Change the authenticated user's password",
      description =
          "Signs out every session (refresh tokens revoked, access tokens invalidated) and returns"
              + " a fresh access token and refresh cookie for the caller.")
  public ResponseEntity<AuthResponse> changePassword(
      Principal principal, @Valid @RequestBody ChangePasswordRequest request) {
    return withRefreshCookie(
        HttpStatus.OK, authService.changePassword(principal.getName(), request));
  }

  @PostMapping("/refresh")
  @Operation(
      summary = "Exchange the refresh token for a new access token and rotated refresh cookie",
      description =
          "Reads the refresh token from the httpOnly cookie; requires the X-Requested-With"
              + " header.")
  public ResponseEntity<AuthResponse> refresh(HttpServletRequest httpRequest) {
    String rawToken = refreshTokenCookies.resolve(httpRequest);
    return withRefreshCookie(HttpStatus.OK, authService.refresh(rawToken));
  }

  @PostMapping("/logout")
  @Operation(summary = "Revoke the presented refresh token and clear the refresh cookie")
  public ResponseEntity<Void> logout(Principal principal, HttpServletRequest httpRequest) {
    authService.logout(principal.getName(), refreshTokenCookies.resolve(httpRequest));
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, refreshTokenCookies.clear().toString())
        .build();
  }

  private ResponseEntity<AuthResponse> withRefreshCookie(HttpStatus status, AuthSession session) {
    return ResponseEntity.status(status)
        .header(
            HttpHeaders.SET_COOKIE, refreshTokenCookies.issue(session.refreshToken()).toString())
        .body(session.response());
  }
}
