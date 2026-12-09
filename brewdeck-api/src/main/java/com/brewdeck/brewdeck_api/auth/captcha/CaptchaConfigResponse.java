package com.brewdeck.brewdeck_api.auth.captcha;

/**
 * {@code enabled}: the forms must send a Turnstile token. {@code siteKey}: the public key for the
 * widget, {@code null} when not configured.
 */
public record CaptchaConfigResponse(boolean enabled, String siteKey) {}
