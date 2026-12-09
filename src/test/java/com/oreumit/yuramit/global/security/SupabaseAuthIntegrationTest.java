package com.oreumit.yuramit.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oreumit.yuramit.TestcontainersConfiguration;
import com.oreumit.yuramit.support.DataServerStub;
import com.oreumit.yuramit.support.SupabaseAuthStub;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 보호 API 요청 → SecurityConfig → SupabaseTokenIntrospector → (가짜) Supabase Auth → 진입점까지 한 번에 탄다.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SupabaseAuthIntegrationTest {

  private static final SupabaseAuthStub SUPABASE = SupabaseAuthStub.start();
  private static final DataServerStub DATA_SERVER = DataServerStub.start();
  private static final long ONE_HOUR_LATER =
      Instant.now().plus(Duration.ofHours(1)).getEpochSecond();

  static {
    DATA_SERVER.replyFixture("GET", "/v1/places", null, 200, "places-v2.json");
    DATA_SERVER.replyFixture("POST", "/v1/itinerary", null, 200, "itinerary-resolved.json");
  }

  @Autowired private MockMvc mockMvc;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("supabase.url", SUPABASE::baseUrl);
    registry.add("supabase.publishable-key", () -> SupabaseAuthStub.PUBLISHABLE_KEY);
    registry.add("supabase.read-timeout", () -> "500ms");
    // 이 테스트는 요청마다 Supabase를 부르는지 본다. 캐시는 SupabaseTokenIntrospectorTest가 본다.
    registry.add("supabase.cache-ttl", () -> "0s");
    registry.add("data-server.base-url", DATA_SERVER::baseUrl);
  }

  @AfterAll
  static void stopStubs() {
    SUPABASE.close();
    DATA_SERVER.close();
  }

  @BeforeEach
  void resetStub() {
    SUPABASE.reset();
  }

  @Test
  @DisplayName("오름잇 Supabase가 확인한 토큰으로 내 정보를 조회하면 오름잇 계정 정보를 준다")
  void returnsOreumitAccount() throws Exception {
    String token = SupabaseAuthStub.token("valid", ONE_HOUR_LATER);
    SUPABASE.reply(token, 200, SupabaseAuthStub.USER_JSON);

    mockMvc
        .perform(bearer(get("/api/v1/users/me"), token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(SupabaseAuthStub.USER_ID))
        .andExpect(jsonPath("$.data.email").value("member@example.com"))
        .andExpect(jsonPath("$.data.nickname").value("오름이"))
        .andExpect(jsonPath("$.data.providers[0]").value("email"))
        .andExpect(jsonPath("$.data.providers[1]").value("kakao"))
        .andExpect(jsonPath("$.data.role").doesNotExist());
    assertThat(SUPABASE.lastApiKey()).isEqualTo(SupabaseAuthStub.PUBLISHABLE_KEY);
  }

  @Test
  @DisplayName("Supabase가 거절한 토큰(만료·위조)으로 내 정보를 조회하면 401로 거절한다")
  void rejectsInvalidToken() throws Exception {
    String token = SupabaseAuthStub.token("expired", ONE_HOUR_LATER);
    SUPABASE.reply(token, 401, "{\"code\":401,\"error_code\":\"bad_jwt\"}");

    mockMvc
        .perform(bearer(get("/api/v1/users/me"), token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
  }

  @Test
  @DisplayName("토큰 없이 내 정보를 조회하면 Supabase를 부르지 않고 401로 거절한다")
  void rejectsMissingToken() throws Exception {
    mockMvc
        .perform(get("/api/v1/users/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
    assertThat(SUPABASE.requestCount()).isZero();
  }

  @Test
  @DisplayName("Supabase가 5xx로 답하면 토큰 탓으로 보지 않고 503으로 답한다")
  void reportsSupabaseServerError() throws Exception {
    String token = SupabaseAuthStub.token("server-error", ONE_HOUR_LATER);
    SUPABASE.reply(token, 502, "bad gateway");

    mockMvc
        .perform(bearer(get("/api/v1/users/me"), token))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("AUTH_SERVER_UNAVAILABLE"));
  }

  @Test
  @DisplayName("Supabase가 시간 제한 안에 답하지 않으면 503으로 답한다")
  void reportsSupabaseTimeout() throws Exception {
    String token = SupabaseAuthStub.token("slow", ONE_HOUR_LATER);
    SUPABASE.replySlowly(token, Duration.ofSeconds(2));

    mockMvc
        .perform(bearer(get("/api/v1/users/me"), token))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("AUTH_SERVER_UNAVAILABLE"));
  }

  @Test
  @DisplayName("공개 API는 토큰이 없거나 잘못돼도 Supabase를 부르지 않고 그대로 응답한다")
  void publicEndpointsIgnoreTokens() throws Exception {
    String invalid = SupabaseAuthStub.token("invalid", ONE_HOUR_LATER);

    mockMvc.perform(get("/api/v1/places")).andExpect(status().isOk());
    mockMvc.perform(bearer(get("/api/v1/places"), invalid)).andExpect(status().isOk());
    mockMvc
        .perform(
            bearer(post("/api/v1/itinerary"), invalid)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeIds\":[\"nax701\",\"kdx26\"]}"))
        .andExpect(status().isOk());
    mockMvc.perform(get("/health")).andExpect(status().isOk());
    assertThat(SUPABASE.requestCount()).isZero();
  }

  @Test
  @DisplayName("걷어낸 로그인 API는 공개 경로가 아니므로 토큰 없이 부르면 401이다")
  void removedLoginEndpointIsNotPublic() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@example.com\",\"password\":\"password1234\"}"))
        .andExpect(status().isUnauthorized());
  }

  private MockHttpServletRequestBuilder bearer(
      MockHttpServletRequestBuilder request, String token) {
    return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
  }
}
