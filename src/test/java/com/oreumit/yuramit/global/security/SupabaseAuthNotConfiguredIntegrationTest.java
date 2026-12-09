package com.oreumit.yuramit.global.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oreumit.yuramit.TestcontainersConfiguration;
import com.oreumit.yuramit.support.DataServerStub;
import com.oreumit.yuramit.support.SupabaseAuthStub;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

// SUPABASE_URL·SUPABASE_PUBLISHABLE_KEY가 없는 배포. 앱은 뜨고 공개 API는 그대로, 보호 API만 503이다.
// 오름잇 Supabase 설정은 application-test.yaml의 빈 값을 그대로 쓴다.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SupabaseAuthNotConfiguredIntegrationTest {

  private static final DataServerStub DATA_SERVER = DataServerStub.start();

  static {
    DATA_SERVER.replyFixture("GET", "/v1/places", null, 200, "places-v2.json");
  }

  @Autowired private MockMvc mockMvc;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("data-server.base-url", DATA_SERVER::baseUrl);
  }

  @AfterAll
  static void stopStub() {
    DATA_SERVER.close();
  }

  @Test
  @DisplayName("인증 설정이 없으면 토큰을 실은 보호 API 요청은 503으로 답한다")
  void protectedEndpointIsUnavailable() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/users/me")
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + SupabaseAuthStub.token("any", 4_102_444_800L)))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("AUTH_SERVER_UNAVAILABLE"));
  }

  @Test
  @DisplayName("인증 설정이 없어도 토큰 없는 보호 API 요청은 401로 답한다")
  void protectedEndpointWithoutTokenIsUnauthorized() throws Exception {
    mockMvc
        .perform(get("/api/v1/users/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
  }

  @Test
  @DisplayName("인증 설정이 없어도 공개 API는 그대로 응답한다")
  void publicEndpointsStillWork() throws Exception {
    mockMvc.perform(get("/api/v1/places")).andExpect(status().isOk());
    mockMvc.perform(get("/health")).andExpect(status().isOk());
    mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
  }
}
