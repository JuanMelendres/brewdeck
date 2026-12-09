package com.brewdeck.brewdeck_api.auth.captcha;

/** Checks a CAPTCHA token with its provider (ADR-025). */
public interface CaptchaVerifier {

  /**
   * Returns {@code true} when the provider accepts the token for one of our hostnames.
   *
   * @throws CaptchaUnavailableException when the provider cannot be reached or answers with an
   *     error, so the caller fails closed
   */
  boolean verify(String token);
}
