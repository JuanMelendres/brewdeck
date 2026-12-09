package com.brewdeck.brewdeck_api.auth.captcha;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public CAPTCHA settings for the anonymous auth forms (ADR-025). Public because the forms have no
 * session, and {@code /api/feature-flags} requires one.
 */
@RestController
@RequestMapping("/api/auth/captcha")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Registration, login, and current-user lookup")
public class CaptchaController {

  private final CaptchaService captchaService;

  @GetMapping
  @Operation(summary = "Whether the auth forms need a Turnstile token, and the public site key")
  public CaptchaConfigResponse config() {
    return new CaptchaConfigResponse(captchaService.isEnabled(), captchaService.siteKey());
  }
}
