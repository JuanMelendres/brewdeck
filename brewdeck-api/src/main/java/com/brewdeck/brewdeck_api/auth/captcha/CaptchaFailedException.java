package com.brewdeck.brewdeck_api.auth.captcha;

/**
 * The CAPTCHA token is missing, invalid, expired or already used. Answered as 400 CAPTCHA_FAILED.
 */
public class CaptchaFailedException extends RuntimeException {
  public CaptchaFailedException() {
    super("CAPTCHA verification failed");
  }
}
