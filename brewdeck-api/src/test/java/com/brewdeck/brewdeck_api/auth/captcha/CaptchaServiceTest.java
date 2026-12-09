package com.brewdeck.brewdeck_api.auth.captcha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.brewdeck.brewdeck_api.featureflag.FeatureFlagService;
import com.brewdeck.brewdeck_api.featureflag.FeatureKeys;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CaptchaServiceTest {

  private static final String URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

  @Mock private FeatureFlagService featureFlagService;
  @Mock private CaptchaVerifier verifier;

  private CaptchaService service(String siteKey, String secretKey) {
    return new CaptchaService(
        featureFlagService, verifier, new CaptchaProperties(siteKey, secretKey, URL, 5, List.of()));
  }

  @Test
  void requireHuman_flagOff_ignoresTheTokenAndNeverCallsTurnstile() {
    // Arrange
    when(featureFlagService.isEnabled(FeatureKeys.TURNSTILE)).thenReturn(false);

    // Act / Assert
    assertThatCode(() -> service("site", "secret").requireHuman(null)).doesNotThrowAnyException();
    verifyNoInteractions(verifier);
  }

  @Test
  void requireHuman_flagOn_blankToken_fails() {
    // Arrange
    when(featureFlagService.isEnabled(FeatureKeys.TURNSTILE)).thenReturn(true);

    // Act / Assert
    assertThatThrownBy(() -> service("site", "secret").requireHuman("  "))
        .isInstanceOf(CaptchaFailedException.class);
    verifyNoInteractions(verifier);
  }

  @Test
  void requireHuman_flagOn_missingKeys_failsClosed() {
    // Arrange
    when(featureFlagService.isEnabled(FeatureKeys.TURNSTILE)).thenReturn(true);

    // Act / Assert
    assertThatThrownBy(() -> service("site", "").requireHuman("token"))
        .isInstanceOf(CaptchaUnavailableException.class);
    verifyNoInteractions(verifier);
  }

  @Test
  void requireHuman_flagOn_rejectedToken_fails() {
    // Arrange
    when(featureFlagService.isEnabled(FeatureKeys.TURNSTILE)).thenReturn(true);
    when(verifier.verify("token")).thenReturn(false);

    // Act / Assert
    assertThatThrownBy(() -> service("site", "secret").requireHuman("token"))
        .isInstanceOf(CaptchaFailedException.class);
  }

  @Test
  void requireHuman_flagOn_acceptedToken_passes() {
    // Arrange
    when(featureFlagService.isEnabled(FeatureKeys.TURNSTILE)).thenReturn(true);
    when(verifier.verify("token")).thenReturn(true);

    // Act
    service("site", "secret").requireHuman("token");

    // Assert
    verify(verifier).verify("token");
  }

  @Test
  void requireHuman_flagOn_turnstileDown_propagatesUnavailable() {
    // Arrange
    when(featureFlagService.isEnabled(FeatureKeys.TURNSTILE)).thenReturn(true);
    when(verifier.verify("token")).thenThrow(new CaptchaUnavailableException("down"));

    // Act / Assert
    assertThatThrownBy(() -> service("site", "secret").requireHuman("token"))
        .isInstanceOf(CaptchaUnavailableException.class);
  }

  @Test
  void siteKey_blankIsReportedAsNull() {
    assertThat(service(" ", "secret").siteKey()).isNull();
    assertThat(service("site", "secret").siteKey()).isEqualTo("site");
  }
}
