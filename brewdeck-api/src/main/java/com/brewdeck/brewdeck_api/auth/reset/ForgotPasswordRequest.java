package com.brewdeck.brewdeck_api.auth.reset;

import com.brewdeck.brewdeck_api.auth.EmailAddresses;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ForgotPasswordRequest(
    @NotBlank @Email @Size(max = 255) String email,
    // Cloudflare Turnstile token (ADR-025). Required only while the auth-turnstile flag is on.
    @Size(max = 2048) String captchaToken) {

  public ForgotPasswordRequest {
    email = EmailAddresses.normalize(email);
  }

  public ForgotPasswordRequest(String email) {
    this(email, null);
  }
}
