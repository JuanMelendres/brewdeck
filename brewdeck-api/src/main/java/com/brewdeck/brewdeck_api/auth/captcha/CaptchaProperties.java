package com.brewdeck.brewdeck_api.auth.captcha;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cloudflare Turnstile settings (ADR-025). {@code siteKey} is public and goes to the browser;
 * {@code secretKey} stays on the server (Secret Manager in hosted environments). {@code
 * allowedHostnames} limits which sites a token may come from; empty skips the check (local runs
 * with Cloudflare's test keys, whose tokens carry no real hostname).
 */
@ConfigurationProperties(prefix = "brewdeck.captcha")
public record CaptchaProperties(
    String siteKey,
    String secretKey,
    @DefaultValue("https://challenges.cloudflare.com/turnstile/v0/siteverify") String verifyUrl,
    @DefaultValue("5") int timeoutSeconds,
    @DefaultValue List<String> allowedHostnames) {

  public boolean hasKeys() {
    return siteKey != null && !siteKey.isBlank() && secretKey != null && !secretKey.isBlank();
  }
}
