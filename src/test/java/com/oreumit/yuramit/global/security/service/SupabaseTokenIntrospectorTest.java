package com.oreumit.yuramit.global.security.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.oreumit.yuramit.global.security.SupabaseProperties;
import com.oreumit.yuramit.global.security.UserPrincipal;
import com.oreumit.yuramit.support.SupabaseAuthStub;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OAuth2IntrospectionException;
import tools.jackson.databind.json.JsonMapper;

class SupabaseTokenIntrospectorTest {

  private static final SupabaseAuthStub STUB = SupabaseAuthStub.start();
  private static final Instant NOW = Instant.parse("2026-12-09T00:00:00Z");
  private static final long ONE_HOUR_LATER = NOW.plus(Duration.ofHours(1)).getEpochSecond();

  private final MutableClock clock = new MutableClock(NOW);

  @AfterAll
  static void stopStub() {
    STUB.close();
  }

  @BeforeEach
  void resetStub() {
    STUB.reset();
  }

  @Test
  @DisplayName("Supabase가 확인해 준 토큰은 오름잇 계정 정보를 담은 사용자로 바뀐다")
  void returnsOreumitUser() {
    String token = SupabaseAuthStub.token("valid", ONE_HOUR_LATER);
    STUB.reply(token, 200, SupabaseAuthStub.USER_JSON);

    UserPrincipal user = (UserPrincipal) introspector(Duration.ofSeconds(60)).introspect(token);

    assertThat(user.id()).isEqualTo(SupabaseAuthStub.USER_ID);
    assertThat(user.email()).isEqualTo("member@example.com");
    assertThat(user.nickname()).isEqualTo("오름이");
    assertThat(user.providers()).containsExactly("email", "kakao");
    assertThat(STUB.lastApiKey()).isEqualTo(SupabaseAuthStub.PUBLISHABLE_KEY);
  }

  @Test
  @DisplayName("이메일과 닉네임이 없는 소셜 회원은 두 값을 null로 둔다")
  void leavesMissingFieldsNull() {
    String token = SupabaseAuthStub.token("social", ONE_HOUR_LATER);
    STUB.reply(
        token,
        200,
        "{\"id\":\""
            + SupabaseAuthStub.USER_ID
            + "\",\"email\":\"\","
            + "\"app_metadata\":{\"provider\":\"custom:naver\"},\"user_metadata\":{}}");

    UserPrincipal user = (UserPrincipal) introspector(Duration.ZERO).introspect(token);

    assertThat(user.email()).isNull();
    assertThat(user.nickname()).isNull();
    assertThat(user.providers()).containsExactly("custom:naver");
  }

  @Test
  @DisplayName("Supabase가 401이나 403으로 거절한 토큰은 잘못된 토큰으로 처리한다")
  void rejectsTokenRefusedBySupabase() {
    String expired = SupabaseAuthStub.token("expired", ONE_HOUR_LATER);
    String badJwt = SupabaseAuthStub.token("bad-jwt", ONE_HOUR_LATER);
    STUB.reply(expired, 401, "{\"code\":401,\"error_code\":\"bad_jwt\"}");
    STUB.reply(badJwt, 403, "{\"code\":403,\"error_code\":\"session_not_found\"}");
    SupabaseTokenIntrospector introspector = introspector(Duration.ofSeconds(60));

    assertThatThrownBy(() -> introspector.introspect(expired))
        .isInstanceOf(BadOpaqueTokenException.class);
    assertThatThrownBy(() -> introspector.introspect(badJwt))
        .isInstanceOf(BadOpaqueTokenException.class);
  }

  @Test
  @DisplayName("Supabase 5xx는 잘못된 토큰과 구분해 인증 서버 장애로 처리한다")
  void reportsServerErrorAsUnavailable() {
    String token = SupabaseAuthStub.token("server-error", ONE_HOUR_LATER);
    STUB.reply(token, 500, "{}");

    assertThatThrownBy(() -> introspector(Duration.ofSeconds(60)).introspect(token))
        .isInstanceOf(OAuth2IntrospectionException.class)
        .isNotInstanceOf(BadOpaqueTokenException.class);
  }

  @Test
  @DisplayName("Supabase가 시간 제한 안에 답하지 않으면 인증 서버 장애로 처리한다")
  void reportsTimeoutAsUnavailable() {
    String token = SupabaseAuthStub.token("slow", ONE_HOUR_LATER);
    STUB.replySlowly(token, Duration.ofSeconds(2));
    SupabaseProperties properties =
        new SupabaseProperties(
            STUB.baseUrl(),
            SupabaseAuthStub.PUBLISHABLE_KEY,
            Duration.ofSeconds(1),
            Duration.ofMillis(300),
            Duration.ZERO);

    assertThatThrownBy(() -> introspector(properties).introspect(token))
        .isInstanceOf(OAuth2IntrospectionException.class)
        .isNotInstanceOf(BadOpaqueTokenException.class);
  }

  @Test
  @DisplayName("사용자 id가 uuid가 아닌 응답은 인증 서버 장애로 처리한다")
  void rejectsResponseWithoutUuid() {
    String token = SupabaseAuthStub.token("no-id", ONE_HOUR_LATER);
    STUB.reply(token, 200, "{\"id\":\"1\"}");

    assertThatThrownBy(() -> introspector(Duration.ofSeconds(60)).introspect(token))
        .isInstanceOf(OAuth2IntrospectionException.class)
        .isNotInstanceOf(BadOpaqueTokenException.class);
  }

  @Test
  @DisplayName("설정이 없으면 Supabase를 부르지 않고 인증 서버 장애로 처리한다")
  void reportsMissingConfigAsUnavailable() {
    SupabaseProperties properties = new SupabaseProperties("", "", null, null, null);

    assertThatThrownBy(
            () ->
                introspector(properties).introspect(SupabaseAuthStub.token("any", ONE_HOUR_LATER)))
        .isInstanceOf(OAuth2IntrospectionException.class)
        .isNotInstanceOf(BadOpaqueTokenException.class);
    assertThat(STUB.requestCount()).isZero();
  }

  @Test
  @DisplayName("확인에 성공한 토큰은 캐시 시간 동안 Supabase를 다시 부르지 않고 지나면 다시 부른다")
  void cachesSuccessUntilTtl() {
    String token = SupabaseAuthStub.token("cached", ONE_HOUR_LATER);
    STUB.reply(token, 200, SupabaseAuthStub.USER_JSON);
    SupabaseTokenIntrospector introspector = introspector(Duration.ofSeconds(60));

    introspector.introspect(token);
    clock.advance(Duration.ofSeconds(59));
    introspector.introspect(token);
    assertThat(STUB.requestCount()).isEqualTo(1);

    clock.advance(Duration.ofSeconds(2));
    introspector.introspect(token);
    assertThat(STUB.requestCount()).isEqualTo(2);
  }

  @Test
  @DisplayName("캐시는 토큰 만료 시각을 넘기지 않는다")
  void doesNotCacheBeyondTokenExpiry() {
    String token = SupabaseAuthStub.token("short", NOW.plusSeconds(10).getEpochSecond());
    STUB.reply(token, 200, SupabaseAuthStub.USER_JSON);
    SupabaseTokenIntrospector introspector = introspector(Duration.ofSeconds(60));

    introspector.introspect(token);
    clock.advance(Duration.ofSeconds(11));
    STUB.reply(token, 401, "{}");

    assertThatThrownBy(() -> introspector.introspect(token))
        .isInstanceOf(BadOpaqueTokenException.class);
    assertThat(STUB.requestCount()).isEqualTo(2);
  }

  @Test
  @DisplayName("거절이나 장애는 캐시하지 않고 다음 요청에서 다시 확인한다")
  void doesNotCacheFailures() {
    String token = SupabaseAuthStub.token("flaky", ONE_HOUR_LATER);
    STUB.reply(token, 503, "{}");
    SupabaseTokenIntrospector introspector = introspector(Duration.ofSeconds(60));

    assertThatThrownBy(() -> introspector.introspect(token))
        .isInstanceOf(OAuth2IntrospectionException.class);
    STUB.reply(token, 200, SupabaseAuthStub.USER_JSON);

    assertThat(introspector.introspect(token).getName()).isEqualTo(SupabaseAuthStub.USER_ID);
    assertThat(STUB.requestCount()).isEqualTo(2);
  }

  private SupabaseTokenIntrospector introspector(Duration cacheTtl) {
    return introspector(
        new SupabaseProperties(
            STUB.baseUrl(), SupabaseAuthStub.PUBLISHABLE_KEY, null, null, cacheTtl));
  }

  private SupabaseTokenIntrospector introspector(SupabaseProperties properties) {
    return new SupabaseTokenIntrospector(properties, JsonMapper.builder().build(), clock);
  }

  private static final class MutableClock extends Clock {

    private Instant now;

    private MutableClock(Instant now) {
      this.now = now;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
