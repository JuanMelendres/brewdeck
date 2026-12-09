package com.brewdeck.brewdeck_api.auth.captcha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TurnstileCaptchaVerifierTest {

  private static final String URL = "https://turnstile.test/siteverify";

  private MockRestServiceServer server;

  private TurnstileCaptchaVerifier verifier(List<String> allowedHostnames) {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    return new TurnstileCaptchaVerifier(
        new CaptchaProperties("site", "secret", URL, 5, allowedHostnames), builder);
  }

  @Test
  void verify_successForAnAllowedHostname_returnsTrue() {
    // Arrange
    TurnstileCaptchaVerifier verifier = verifier(List.of("dev.brewdeck.com.mx"));
    server
        .expect(requestTo(URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(
            content().formDataContains(java.util.Map.of("secret", "secret", "response", "tok")))
        .andRespond(
            withSuccess(
                "{\"success\":true,\"hostname\":\"dev.brewdeck.com.mx\",\"error-codes\":[],"
                    + "\"challenge_ts\":\"2026-12-08T00:00:00Z\"}",
                MediaType.APPLICATION_JSON));

    // Act / Assert
    assertThat(verifier.verify("tok")).isTrue();
    server.verify();
  }

  @Test
  void verify_rejectedToken_returnsFalse() {
    // Arrange
    TurnstileCaptchaVerifier verifier = verifier(List.of());
    server
        .expect(requestTo(URL))
        .andRespond(
            withSuccess(
                "{\"success\":false,\"error-codes\":[\"timeout-or-duplicate\"]}",
                MediaType.APPLICATION_JSON));

    // Act / Assert
    assertThat(verifier.verify("tok")).isFalse();
  }

  @Test
  void verify_tokenForAnotherHostname_returnsFalse() {
    // Arrange
    TurnstileCaptchaVerifier verifier = verifier(List.of("dev.brewdeck.com.mx"));
    server
        .expect(requestTo(URL))
        .andRespond(
            withSuccess(
                "{\"success\":true,\"hostname\":\"evil.example.com\"}",
                MediaType.APPLICATION_JSON));

    // Act / Assert
    assertThat(verifier.verify("tok")).isFalse();
  }

  @Test
  void verify_noHostnameList_acceptsAnyHostname() {
    // Arrange
    TurnstileCaptchaVerifier verifier = verifier(List.of());
    server
        .expect(requestTo(URL))
        .andRespond(
            withSuccess(
                "{\"success\":true,\"hostname\":\"example.com\"}", MediaType.APPLICATION_JSON));

    // Act / Assert
    assertThat(verifier.verify("tok")).isTrue();
  }

  @Test
  void verify_turnstileServerError_failsClosed() {
    // Arrange
    TurnstileCaptchaVerifier verifier = verifier(List.of());
    server.expect(requestTo(URL)).andRespond(withServerError());

    // Act / Assert
    assertThatThrownBy(() -> verifier.verify("tok"))
        .isInstanceOf(CaptchaUnavailableException.class);
  }
}
