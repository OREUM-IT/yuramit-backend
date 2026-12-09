package com.oreumit.yuramit.global.security.service;

import com.oreumit.yuramit.global.security.SupabaseProperties;
import com.oreumit.yuramit.global.security.SupabaseProperties.Connection;
import com.oreumit.yuramit.global.security.UserPrincipal;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OAuth2IntrospectionException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// 오름잇 Supabase access token 확인. 토큰을 직접 풀지 않고 Supabase Auth 서버에 물어본다
// (GET {SUPABASE_URL}/auth/v1/user, apikey = publishable 키). 오름잇 백엔드(requireMember)와
// yuramit-web(travel-cloud)이 같은 방식으로 확인한다.
//
// 실패는 두 가지로 나눈다 (docs/security.md '인증 실패 응답').
// - BadOpaqueTokenException → 401 AUTH_TOKEN_INVALID: Supabase가 토큰을 거절했다(만료·위조·로그아웃).
// - OAuth2IntrospectionException → 503 AUTH_SERVER_UNAVAILABLE: 설정이 없거나, 시간 초과·5xx·429·
//   네트워크 오류·모양이 다른 응답처럼 토큰이 맞는지 알 수 없다.
//
// 토큰 원문은 로그·예외 메시지·캐시 키 어디에도 남기지 않는다. 캐시 키는 SHA-256 해시다.
@Slf4j
@Component
public class SupabaseTokenIntrospector implements OpaqueTokenIntrospector {

  private static final String USER_PATH = "/auth/v1/user";
  private static final String API_KEY_HEADER = "apikey";

  // Supabase access token(JWT)은 1~2KB다. 이보다 길면 부르지 않고 거절한다 (오름잇 requireMember와 같은 상한).
  private static final int TOKEN_MAX_LENGTH = 8192;
  // /auth/v1/user 응답 상한. 넘으면 모양이 다른 응답으로 본다 (yuramit-web과 같은 상한).
  private static final int BODY_MAX_BYTES = 65536;
  // 캐시에 둘 수 있는 토큰 수. 차면 만료된 것을 지우고, 그래도 차 있으면 새로 넣지 않는다.
  private static final int CACHE_MAX_ENTRIES = 1000;

  private static final Pattern UUID =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  private final @Nullable Connection connection;
  private final @Nullable RestClient restClient;
  private final ObjectMapper objectMapper;
  private final Duration cacheTtl;
  private final Clock clock;
  private final Map<String, CachedUser> cache = new ConcurrentHashMap<>();

  private record CachedUser(UserPrincipal principal, Instant until) {}

  @Autowired
  public SupabaseTokenIntrospector(SupabaseProperties properties, ObjectMapper objectMapper) {
    this(properties, objectMapper, Clock.systemUTC());
  }

  SupabaseTokenIntrospector(SupabaseProperties properties, ObjectMapper objectMapper, Clock clock) {
    Optional<Connection> resolved = properties.connection();
    this.connection = resolved.orElse(null);
    this.objectMapper = objectMapper;
    this.cacheTtl = properties.cacheTtl();
    this.clock = clock;
    if (resolved.isEmpty()) {
      // 값은 남기지 않는다. 어느 변수를 봐야 하는지만 알린다.
      log.warn(
          "[회원 인증 설정 없음] SUPABASE_URL·SUPABASE_PUBLISHABLE_KEY가 없거나 형식이 틀렸습니다."
              + " 보호 API는 503으로 거절합니다.");
      this.restClient = null;
      return;
    }
    // JDK HttpClient는 기본값이 리다이렉트를 따라가지 않는다(Redirect.NEVER). 토큰을 다른 곳으로 보내지 않는다.
    HttpClient httpClient =
        HttpClient.newBuilder()
            .connectTimeout(properties.connectTimeout())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(properties.readTimeout());
    this.restClient =
        RestClient.builder().baseUrl(connection.origin()).requestFactory(factory).build();
  }

  @Override
  public OAuth2AuthenticatedPrincipal introspect(String token) {
    if (connection == null || restClient == null) {
      throw new OAuth2IntrospectionException("회원 인증 설정이 없습니다.");
    }
    if (token.length() > TOKEN_MAX_LENGTH) {
      throw new BadOpaqueTokenException("토큰이 너무 깁니다.");
    }

    String key = sha256(token);
    Instant now = clock.instant();
    CachedUser cached = cache.get(key);
    if (cached != null) {
      if (cached.until().isAfter(now)) {
        return cached.principal();
      }
      cache.remove(key, cached);
    }

    UserPrincipal principal = fetchUser(token);
    remember(key, token, principal, now);
    return principal;
  }

  private UserPrincipal fetchUser(String token) {
    try {
      return restClient
          .get()
          .uri(USER_PATH)
          .header(API_KEY_HEADER, connection.publishableKey())
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
          .accept(MediaType.APPLICATION_JSON)
          .exchange(
              (request, response) -> {
                int status = response.getStatusCode().value();
                // 429(요청 과다)는 토큰 탓이 아니므로 503 쪽으로 보낸다.
                if (response.getStatusCode().is4xxClientError() && status != 429) {
                  throw new BadOpaqueTokenException("인증 서버가 토큰을 거절했습니다. status=" + status);
                }
                if (!response.getStatusCode().is2xxSuccessful()) {
                  log.warn("[회원 인증 서버 오류] status={}", status);
                  throw new OAuth2IntrospectionException("인증 서버 응답 오류 status=" + status);
                }
                return parseUser(readBounded(response.getBody()));
              });
    } catch (OAuth2IntrospectionException e) {
      // BadOpaqueTokenException(401)도 이 하위 타입이다. 그대로 던진다.
      throw e;
    } catch (RuntimeException e) {
      // 시간 초과·연결 실패. 예외 메시지에 요청 헤더가 실리지 않지만 종류만 남긴다.
      log.warn("[회원 인증 서버 연결 실패] {}", e.getClass().getSimpleName());
      throw new OAuth2IntrospectionException("인증 서버에 연결하지 못했습니다.");
    }
  }

  private byte[] readBounded(InputStream body) throws IOException {
    byte[] bytes = body.readNBytes(BODY_MAX_BYTES + 1);
    if (bytes.length > BODY_MAX_BYTES) {
      throw new OAuth2IntrospectionException("인증 서버 응답이 너무 큽니다.");
    }
    return bytes;
  }

  private UserPrincipal parseUser(byte[] body) {
    JsonNode user;
    try {
      user = objectMapper.readTree(body);
    } catch (JacksonException e) {
      throw new OAuth2IntrospectionException("인증 서버 응답을 읽지 못했습니다.");
    }
    String id = user != null && user.isObject() ? text(user.path("id")) : null;
    if (id == null || !UUID.matcher(id).matches()) {
      throw new OAuth2IntrospectionException("인증 서버 응답에 사용자 id가 없습니다.");
    }
    return new UserPrincipal(
        id.toLowerCase(Locale.ROOT),
        text(user.path("email")),
        text(user.path("user_metadata").path("oreum_profile").path("nickname")),
        providers(user));
  }

  // 연결된 로그인 수단: identities[].provider와 app_metadata.providers·provider를 합친다
  // (중복 없이, 나온 순서. yuramit-web userProviders와 같은 규칙).
  private List<String> providers(JsonNode user) {
    Set<String> providers = new LinkedHashSet<>();
    for (JsonNode identity : user.path("identities")) {
      addText(providers, identity.path("provider"));
    }
    JsonNode appMetadata = user.path("app_metadata");
    for (JsonNode provider : appMetadata.path("providers")) {
      addText(providers, provider);
    }
    addText(providers, appMetadata.path("provider"));
    return new ArrayList<>(providers);
  }

  private void addText(Set<String> target, JsonNode node) {
    String value = text(node);
    if (value != null) {
      target.add(value);
    }
  }

  // 빈 문자열·공백은 없는 값으로 본다.
  private @Nullable String text(JsonNode node) {
    if (node == null || !node.isString()) {
      return null;
    }
    String value = node.asString().trim();
    return value.isEmpty() ? null : value;
  }

  // 확인에 성공한 토큰만 캐시한다. 실패는 캐시하지 않는다(다음 요청이 다시 물어본다).
  // 유효 시간은 cacheTtl과 토큰 exp 중 이른 쪽이다. exp를 읽지 못하면 캐시하지 않는다.
  // exp는 서명을 확인하지 않고 읽지만, 캐시 기간을 줄이는 데만 쓰므로 위조해도 얻는 것이 없다.
  private void remember(String key, String token, UserPrincipal principal, Instant now) {
    if (cacheTtl.isZero() || cacheTtl.isNegative()) {
      return;
    }
    Instant expiresAt = readExpiry(token);
    if (expiresAt == null) {
      return;
    }
    Instant until = now.plus(cacheTtl);
    if (expiresAt.isBefore(until)) {
      until = expiresAt;
    }
    if (!until.isAfter(now)) {
      return;
    }
    if (cache.size() >= CACHE_MAX_ENTRIES) {
      cache.values().removeIf(entry -> !entry.until().isAfter(now));
      if (cache.size() >= CACHE_MAX_ENTRIES) {
        return;
      }
    }
    cache.put(key, new CachedUser(principal, until));
  }

  private @Nullable Instant readExpiry(String token) {
    String[] parts = token.split("\\.", -1);
    if (parts.length != 3) {
      return null;
    }
    try {
      JsonNode payload = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
      JsonNode exp = payload.path("exp");
      return exp.canConvertToLong() ? Instant.ofEpochSecond(exp.longValue()) : null;
    } catch (IllegalArgumentException | JacksonException | DateTimeException e) {
      return null;
    }
  }

  private static String sha256(String token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
