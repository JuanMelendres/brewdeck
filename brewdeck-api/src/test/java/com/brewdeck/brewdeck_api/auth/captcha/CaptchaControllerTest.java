package com.brewdeck.brewdeck_api.auth.captcha;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class CaptchaControllerTest {

  @Mock private CaptchaService captchaService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new CaptchaController(captchaService)).build();
  }

  @Test
  void config_enabled_returnsTheSiteKey() throws Exception {
    // Arrange
    when(captchaService.isEnabled()).thenReturn(true);
    when(captchaService.siteKey()).thenReturn("0x4AAAA-site");

    // Act / Assert
    mockMvc
        .perform(get("/api/auth/captcha"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(true))
        .andExpect(jsonPath("$.siteKey").value("0x4AAAA-site"));
  }

  @Test
  void config_disabled_returnsEnabledFalse() throws Exception {
    // Arrange
    when(captchaService.isEnabled()).thenReturn(false);

    // Act / Assert
    mockMvc
        .perform(get("/api/auth/captcha"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(false));
  }
}
