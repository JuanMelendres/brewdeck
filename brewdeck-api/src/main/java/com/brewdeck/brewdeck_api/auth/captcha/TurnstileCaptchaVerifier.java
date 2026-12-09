package com.brewdeck.brewdeck_api.auth.captcha;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cloudflare Turnstile {@code siteverify} (ADR-025). Tokens are single use and expire after five
 * minutes; Cloudflare reports both as {@code success=false}. Transport errors, timeouts and empty
 * answers raise {@link CaptchaUnavailableException} so the caller fails closed.
 */
@Slf4j
@Component
public class TurnstileCaptchaVerifier implements CaptchaVerifier {

  private final RestClient client;
  private final CaptchaProperties properties;

  @Autowired
  public TurnstileCaptchaVerifier(CaptchaProperties properties) {
    this(properties, RestClient.builder().requestFactory(timeouts(properties)));
  }

  /** Tests pass a builder bound to a mock server. */
  TurnstileCaptchaVerifier(CaptchaProperties properties, RestClient.Builder builder) {
    this.properties = properties;
    this.client = builder.build();
  }

  private static SimpleClientHttpRequestFactory timeouts(CaptchaProperties properties) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(properties.timeoutSeconds()));
    requestFactory.setReadTimeout(Duration.ofSeconds(properties.timeoutSeconds()));
    return requestFactory;
  }

  @Override
  public boolean verify(String token) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("secret", properties.secretKey());
    form.add("response", token);
    SiteverifyResponse answer;
    try {
      answer =
          client
              .post()
              .uri(properties.verifyUrl())
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .body(form)
              .retrieve()
              .body(SiteverifyResponse.class);
    } catch (RestClientException exception) {
      log.warn("Turnstile siteverify failed: {}", exception.getClass().getSimpleName());
      throw new CaptchaUnavailableException("Turnstile siteverify failed", exception);
    }
    if (answer == null) {
      throw new CaptchaUnavailableException("Turnstile siteverify returned no body");
    }
    if (!answer.success()) {
      return false;
    }
    if (!properties.allowedHostnames().isEmpty()
        && !properties.allowedHostnames().contains(answer.hostname())) {
      log.warn("Turnstile token issued for an unexpected hostname; rejected");
      return false;
    }
    return true;
  }

  /** The parts of Cloudflare's answer BrewDeck uses; error codes are not logged or returned. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record SiteverifyResponse(boolean success, String hostname) {}
}
