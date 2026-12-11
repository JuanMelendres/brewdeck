package com.brewdeck.brewdeck_api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.brewdeck.brewdeck_api.auth.refresh.InvalidRefreshTokenException;
import com.brewdeck.brewdeck_api.auth.refresh.RefreshTokenCookies;
import com.brewdeck.brewdeck_api.common.i18n.TestMessages;
import jakarta.servlet.http.Cookie;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

// Uses a standalone MockMvc wired with the real GlobalExceptionHandler so status mapping is
// exercised.
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

  @Mock private AuthService authService;

  private MockMvc mockMvc;
  private final ObjectMapper objectMapper = new ObjectMapper();

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new AuthController(
                    authService,
                    new RefreshTokenCookies(
                        "brewdeck_refresh", "/api/auth", true, "Strict", Duration.ofDays(7))))
            .setControllerAdvice(
                new com.brewdeck.brewdeck_api.common.error.GlobalExceptionHandler(
                    TestMessages.messageSource()))
            .build();
  }

  @Test
  void registration_open_returnsOpenTrue() throws Exception {
    // Arrange
    org.mockito.Mockito.when(authService.isRegistrationOpen()).thenReturn(true);

    // Act / Assert
    mockMvc
        .perform(get("/api/auth/registration"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.open").value(true));
  }

  @Test
  void registration_closed_returnsOpenFalse() throws Exception {
    // Arrange
    org.mockito.Mockito.when(authService.isRegistrationOpen()).thenReturn(false);

    // Act / Assert
    mockMvc
        .perform(get("/api/auth/registration"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.open").value(false));
  }

  @Test
  void register_whileRegistrationIsClosed_returns404() throws Exception {
    // Arrange
    doThrow(
            new com.brewdeck.brewdeck_api.featureflag.FeatureDisabledException(
                com.brewdeck.brewdeck_api.featureflag.FeatureKeys.REGISTRATION,
                org.springframework.http.HttpStatus.NOT_FOUND))
        .when(authService)
        .register(any(RegisterRequest.class));

    // Act / Assert
    mockMvc
        .perform(
            post("/api/auth/register")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new RegisterRequest("closed@example.com", "brew-test-pass-001"))))
        .andExpect(status().isNotFound());
  }

  @Test
  void login_failedCaptcha_returns400WithCaptchaFailedCode() throws Exception {
    // Arrange
    doThrow(new com.brewdeck.brewdeck_api.auth.captcha.CaptchaFailedException())
        .when(authService)
        .login(any(LoginRequest.class));

    // Act / Assert
    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("user@example.com", "brew-test-pass-001", "bad-token"))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CAPTCHA_FAILED"));
  }

  @Test
  void register_captchaUnavailable_returns503WithCaptchaUnavailableCode() throws Exception {
    // Arrange
    doThrow(
            new com.brewdeck.brewdeck_api.auth.captcha.CaptchaUnavailableException(
                "Turnstile siteverify failed"))
        .when(authService)
        .register(any(RegisterRequest.class));

    // Act / Assert
    mockMvc
        .perform(
            post("/api/auth/register")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new RegisterRequest(
                            "new@example.com", "brew-test-pass-001", null, "some-token"))))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("CAPTCHA_UNAVAILABLE"));
  }

  @Test
  void register_returns202WithAGenericMessage_andNoSession() throws Exception {
    mockMvc
        .perform(
            post("/api/auth/register")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new RegisterRequest("new@example.com", "brew-test-pass-001"))))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.message").value("Check your email to finish creating your account."))
        .andExpect(jsonPath("$.token").doesNotExist())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .doesNotExist(HttpHeaders.SET_COOKIE));
    verify(authService).register(new RegisterRequest("new@example.com", "brew-test-pass-001"));
  }

  @Test
  void register_invalidEmailReturns400() throws Exception {
    mockMvc
        .perform(
            post("/api/auth/register")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(new RegisterRequest("not-an-email", "short"))))
        .andExpect(status().isBadRequest());
  }

  @Test
  void login_badCredentialsReturns401() throws Exception {
    when(authService.login(any()))
        .thenThrow(new BadCredentialsException("Invalid email or password"));

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new LoginRequest("brewer@example.com", "wrong"))))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void updateProfile_returns200WithUpdatedName() throws Exception {
    Principal principal = () -> "brewer@example.com";
    when(authService.updateProfile(eq("brewer@example.com"), any()))
        .thenReturn(
            new UserResponse(
                1L,
                "brewer@example.com",
                "Barista Bob",
                true,
                Role.USER,
                null,
                null,
                Instant.parse("2026-07-09T00:00:00Z")));

    mockMvc
        .perform(
            patch("/api/auth/me")
                .principal(principal)
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(new UpdateProfileRequest("Barista Bob"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Barista Bob"));
  }

  @Test
  void updateTheme_returns200WithThePreference() throws Exception {
    Principal principal = () -> "brewer@example.com";
    when(authService.updateTheme(eq("brewer@example.com"), any()))
        .thenReturn(
            new UserResponse(
                1L,
                "brewer@example.com",
                "Barista Bob",
                true,
                Role.USER,
                ThemePreference.DARK,
                null,
                Instant.parse("2026-07-09T00:00:00Z")));

    mockMvc
        .perform(
            put("/api/auth/me/theme")
                .principal(principal)
                .contentType("application/json")
                .content("{\"themePreference\":\"DARK\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.themePreference").value("DARK"))
        .andExpect(jsonPath("$.displayName").value("Barista Bob"));
  }

  @Test
  void updateLanguage_returns200WithTheNewLanguage() throws Exception {
    Principal principal = () -> "brewer@example.com";
    when(authService.updateLanguage(eq("brewer@example.com"), any()))
        .thenReturn(
            new UserResponse(
                1L, "brewer@example.com", null, true, Role.USER, null, Language.ES, Instant.now()));

    mockMvc
        .perform(
            put("/api/auth/me/language")
                .principal(principal)
                .contentType("application/json")
                .content("{\"language\":\"ES\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.language").value("ES"));
  }

  @Test
  void updateLanguage_unknownLanguageReturns400() throws Exception {
    Principal principal = () -> "brewer@example.com";

    mockMvc
        .perform(
            put("/api/auth/me/language")
                .principal(principal)
                .contentType("application/json")
                .content("{\"language\":\"FR\"}"))
        .andExpect(status().isBadRequest());
    verify(authService, never()).updateLanguage(anyString(), any());
  }

  @Test
  void updateTheme_missingPreferenceReturns400() throws Exception {
    Principal principal = () -> "brewer@example.com";

    mockMvc
        .perform(
            put("/api/auth/me/theme")
                .principal(principal)
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.validationErrors.themePreference").exists());
    verify(authService, never()).updateTheme(anyString(), any());
  }

  @Test
  void updateTheme_unknownPreferenceReturns400() throws Exception {
    Principal principal = () -> "brewer@example.com";

    mockMvc
        .perform(
            put("/api/auth/me/theme")
                .principal(principal)
                .contentType("application/json")
                .content("{\"themePreference\":\"SEPIA\"}"))
        .andExpect(status().isBadRequest());
    verify(authService, never()).updateTheme(anyString(), any());
  }

  @Test
  void changePassword_returns200WithAFreshSessionForTheCaller() throws Exception {
    Principal principal = () -> "brewer@example.com";
    when(authService.changePassword(eq("brewer@example.com"), any()))
        .thenReturn(
            new AuthSession(
                new AuthResponse(
                    "new-jwt", Instant.parse("2026-07-09T00:00:00Z"), "brewer@example.com"),
                "new-refresh"));

    mockMvc
        .perform(
            post("/api/auth/change-password")
                .principal(principal)
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest("brew-test-pass-001", "brew-new-pass-0001"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.token").value("new-jwt"))
        .andExpect(jsonPath("$.refreshToken").doesNotExist())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string(
                    HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("new-refresh")));
  }

  @Test
  void changePassword_wrongCurrentReturns400() throws Exception {
    Principal principal = () -> "brewer@example.com";
    doThrow(new InvalidCurrentPasswordException("Current password is incorrect"))
        .when(authService)
        .changePassword(eq("brewer@example.com"), any());

    mockMvc
        .perform(
            post("/api/auth/change-password")
                .principal(principal)
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest("wrong", "brew-new-pass-0001"))))
        .andExpect(status().isBadRequest());
  }

  @Test
  void changePassword_shortNewPasswordReturns400() throws Exception {
    Principal principal = () -> "brewer@example.com";

    mockMvc
        .perform(
            post("/api/auth/change-password")
                .principal(principal)
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        new ChangePasswordRequest("brew-test-pass-001", "short"))))
        .andExpect(status().isBadRequest());
  }

  @Test
  void refreshReturns200_withTheAccessTokenInTheBody_andTheRefreshTokenOnlyInTheCookie()
      throws Exception {
    when(authService.refresh("old-refresh"))
        .thenReturn(
            new AuthSession(
                new AuthResponse("new-jwt", Instant.parse("2026-07-14T00:15:00Z"), "u@example.com"),
                "new-refresh"));

    String setCookie =
        mockMvc
            .perform(
                post("/api/auth/refresh")
                    .cookie(new Cookie("brewdeck_refresh", "old-refresh"))
                    .header("X-Requested-With", "fetch"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").value("new-jwt"))
            .andExpect(jsonPath("$.email").value("u@example.com"))
            // Never exposed to page scripts.
            .andExpect(jsonPath("$.refreshToken").doesNotExist())
            .andReturn()
            .getResponse()
            .getHeader(HttpHeaders.SET_COOKIE);

    assertThat(setCookie).startsWith("brewdeck_refresh=new-refresh");
  }

  @Test
  void refreshReturns401OnInvalidToken() throws Exception {
    when(authService.refresh("bad")).thenThrow(new InvalidRefreshTokenException("bad"));

    mockMvc
        .perform(
            post("/api/auth/refresh")
                .cookie(new Cookie("brewdeck_refresh", "bad"))
                .header("X-Requested-With", "fetch"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Refresh token is invalid or has expired"));
  }

  @Test
  void refreshReturns401WhenNoTokenIsPresented() throws Exception {
    when(authService.refresh(null)).thenThrow(new InvalidRefreshTokenException("Missing"));

    mockMvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
  }

  @Test
  void login_setsTheRefreshTokenAsAHardenedCookie() throws Exception {
    when(authService.login(any()))
        .thenReturn(
            new AuthSession(
                new AuthResponse("jwt", Instant.parse("2026-07-09T00:00:00Z"), "u@example.com"),
                "r1"));

    String setCookie =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType("application/json")
                    .content("{\"email\":\"u@example.com\",\"password\":\"brew-test-pass-001\"}"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getHeader(HttpHeaders.SET_COOKIE);

    assertThat(setCookie)
        .startsWith("brewdeck_refresh=r1")
        .contains("Path=/api/auth")
        .contains("Max-Age=604800")
        .contains("Secure")
        .contains("HttpOnly")
        .contains("SameSite=Strict");
  }

  @Test
  void refresh_ignoresATokenInTheBody() throws Exception {
    when(authService.refresh(null)).thenThrow(new InvalidRefreshTokenException("Missing"));

    mockMvc
        .perform(
            post("/api/auth/refresh")
                .header("X-Requested-With", "fetch")
                .contentType("application/json")
                .content("{\"refreshToken\":\"from-body\"}"))
        .andExpect(status().isUnauthorized());

    verify(authService, never()).refresh("from-body");
  }

  @Test
  void refresh_readsTheCookie_andRotatesIt() throws Exception {
    when(authService.refresh("from-cookie"))
        .thenReturn(
            new AuthSession(
                new AuthResponse("jwt", Instant.parse("2026-07-09T00:00:00Z"), "u@example.com"),
                "r2"));

    String setCookie =
        mockMvc
            .perform(
                post("/api/auth/refresh")
                    .cookie(new Cookie("brewdeck_refresh", "from-cookie"))
                    .header("X-Requested-With", "fetch"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getHeader(HttpHeaders.SET_COOKIE);

    assertThat(setCookie).startsWith("brewdeck_refresh=r2");
  }

  @Test
  void refresh_withCookieButNoCsrfHeader_isForbidden() throws Exception {
    mockMvc
        .perform(post("/api/auth/refresh").cookie(new Cookie("brewdeck_refresh", "from-cookie")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Missing X-Requested-With header"));

    verify(authService, never()).refresh(anyString());
  }

  @Test
  void logout_revokesTheCookieTokenAndClearsTheCookie() throws Exception {
    String setCookie =
        mockMvc
            .perform(
                post("/api/auth/logout")
                    .principal(() -> "u@example.com")
                    .cookie(new Cookie("brewdeck_refresh", "from-cookie"))
                    .header("X-Requested-With", "fetch"))
            .andExpect(status().isNoContent())
            .andReturn()
            .getResponse()
            .getHeader(HttpHeaders.SET_COOKIE);

    verify(authService).logout("u@example.com", "from-cookie");
    assertThat(setCookie).startsWith("brewdeck_refresh=;").contains("Max-Age=0");
  }

  @Test
  void logout_ignoresATokenInTheBody_butStillClearsTheCookie() throws Exception {
    mockMvc
        .perform(
            post("/api/auth/logout")
                .principal(() -> "u@example.com")
                .contentType("application/json")
                .content("{\"refreshToken\":\"some-refresh\"}"))
        .andExpect(status().isNoContent());

    verify(authService).logout(eq("u@example.com"), isNull());
  }
}
