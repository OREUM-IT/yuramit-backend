package com.oreumit.yuramit.global.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 오름잇(oreumit) Supabase 프로젝트 설정. 유람잇 계정은 오름잇 계정을 그대로 쓴다 (docs/security.md).
// 프로젝트 주소와 publishable 키는 공개용 값이지만 코드에 적지 않고 환경변수(SUPABASE_URL,
// SUPABASE_PUBLISHABLE_KEY)에서만 읽는다.
//
// 값이 없거나 틀려도 앱은 뜬다. 공개 API는 그대로 동작하고, 보호 API만 503으로 거절한다.
// 그래서 @NotBlank로 막지 않고 connection()이 빈 값을 돌려주게 한다.
@ConfigurationProperties(prefix = "supabase")
public record SupabaseProperties(
    @Nullable String url,
    @Nullable String publishableKey,
    @Nullable Duration connectTimeout,
    @Nullable Duration readTimeout,
    @Nullable Duration cacheTtl) {

  // publishable 키로 받을 수 있는 가장 긴 길이. 옛 anon JWT 키(200자 남짓)도 받는다 (yuramit-web과 같다).
  private static final int KEY_MAX_LENGTH = 512;
  private static final Pattern KEY_PATTERN = Pattern.compile("^[\\w.-]+$");
  // secret 키는 RLS를 건너뛰는 서버 전용 키다. 이 서버는 사용자 토큰 확인만 하므로 받지 않는다.
  private static final String SECRET_KEY_PREFIX = "sb_secret_";

  public SupabaseProperties {
    // 인증 서버가 느려도 요청 스레드가 오래 묶이지 않게 짧게 잡는다.
    connectTimeout = connectTimeout == null ? Duration.ofSeconds(3) : connectTimeout;
    readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
    // 확인에 성공한 토큰만 이 시간 동안 다시 쓴다. 0이면 캐시하지 않는다 (docs/security.md '캐시').
    cacheTtl = cacheTtl == null ? Duration.ofSeconds(60) : cacheTtl;
  }

  // 주소·키가 모두 맞으면 접속 정보, 하나라도 없거나 틀리면 빈 값(인증이 설정되지 않은 배포).
  public Optional<Connection> connection() {
    String origin = parseOrigin(url);
    String key = publishableKey == null ? "" : publishableKey.trim();
    if (origin == null || key.isEmpty()) {
      return Optional.empty();
    }
    if (key.length() > KEY_MAX_LENGTH
        || !KEY_PATTERN.matcher(key).matches()
        || key.startsWith(SECRET_KEY_PREFIX)) {
      return Optional.empty();
    }
    return Optional.of(new Connection(origin, key));
  }

  // 프로젝트 주소 거르기 (yuramit-web src/lib/supabase/config.ts의 parseSupabaseUrl과 같은 규칙).
  // https(로컬 가짜 서버만 http://localhost · 127.0.0.1)이고 경로·쿼리·계정 정보가 없는 주소만 받아
  // origin(끝에 / 없음)으로 돌려준다. 아니면 null. 이 주소에 고정 경로(/auth/v1/user)만 붙여 부른다.
  static @Nullable String parseOrigin(@Nullable String value) {
    String raw = value == null ? "" : value.trim();
    if (raw.isEmpty()) {
      return null;
    }
    URI uri;
    try {
      uri = new URI(raw);
    } catch (URISyntaxException e) {
      return null;
    }
    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    if (host.isEmpty() || uri.isOpaque()) {
      return null;
    }
    boolean local = host.equals("localhost") || host.equals("127.0.0.1");
    if (!scheme.equals("https") && !(local && scheme.equals("http"))) {
      return null;
    }
    if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
      return null;
    }
    String path = uri.getRawPath();
    if (path != null && !path.isEmpty() && !path.equals("/")) {
      return null;
    }
    return scheme + "://" + host + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
  }

  // 검증을 통과한 접속 정보. toString()에 키를 싣지 않는다 (공개 값이라도 로그에 남길 이유가 없다).
  public record Connection(String origin, String publishableKey) {

    @Override
    public String toString() {
      return "Connection[origin=" + origin + "]";
    }
  }
}
