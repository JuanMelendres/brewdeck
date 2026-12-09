package com.brewdeck.brewdeck_api.auth.captcha;

/**
 * The CAPTCHA could not be checked (provider unreachable, timed out, or keys not configured).
 * BrewDeck fails closed (ADR-025): answered as 503 CAPTCHA_UNAVAILABLE.
 */
public class CaptchaUnavailableException extends RuntimeException {
  public CaptchaUnavailableException(String message) {
    super(message);
  }

  public CaptchaUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
