package com.oreumit.yuramit.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

// 테스트용 가짜 오름잇 Supabase Auth 서버. GET /auth/v1/user만 답한다.
// 진짜 HTTP로 답하므로 RestClient의 시간 제한·상태 코드 처리를 그대로 탄다.
// 토큰마다 답을 정해 두고, 정하지 않은 토큰에는 Supabase처럼 401을 준다.
public final class SupabaseAuthStub implements AutoCloseable {

  public static final String PUBLISHABLE_KEY = "sb_publishable_test-key";
  public static final String USER_ID = "3f6c1a52-8e0b-4c1d-9a7e-2b5d4f8c9e01";

  // Supabase가 실제로 주는 /auth/v1/user 응답에서 이 서버가 읽는 필드만 남긴 모양이다.
  public static final String USER_JSON =
      """
      {
        "id": "3F6C1A52-8E0B-4C1D-9A7E-2B5D4F8C9E01",
        "aud": "authenticated",
        "role": "authenticated",
        "email": "member@example.com",
        "app_metadata": {"provider": "email", "providers": ["email", "kakao"]},
        "user_metadata": {"oreum_profile": {"nickname": " 오름이 ", "full_name": ""}},
        "identities": [{"provider": "email"}, {"provider": "kakao"}]
      }
      """;

  private final HttpServer server;
  private final Map<String, Reply> replies = new ConcurrentHashMap<>();
  private final AtomicInteger requestCount = new AtomicInteger();
  private final AtomicReference<String> lastApiKey = new AtomicReference<>();

  private record Reply(int status, String body, Duration delay) {}

  private SupabaseAuthStub(HttpServer server) {
    this.server = server;
  }

  public static SupabaseAuthStub start() {
    try {
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      SupabaseAuthStub stub = new SupabaseAuthStub(server);
      server.createContext("/auth/v1/user", stub::handle);
      // 지연 응답이 다른 요청을 막지 않게 요청마다 스레드를 쓴다.
      server.setExecutor(Executors.newCachedThreadPool());
      server.start();
      return stub;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  // exp(초)를 담은 JWT 모양 토큰. 서명은 가짜다. 이 서버는 서명을 보지 않고 Supabase에 묻는다.
  public static String token(String name, long expEpochSeconds) {
    Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    String header = encoder.encodeToString("{\"alg\":\"ES256\",\"typ\":\"JWT\"}".getBytes());
    String payload =
        encoder.encodeToString(
            ("{\"sub\":\"" + name + "\",\"exp\":" + expEpochSeconds + "}").getBytes());
    return header + "." + payload + "." + encoder.encodeToString(name.getBytes());
  }

  public String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  public void reply(String token, int status, String body) {
    replies.put(token, new Reply(status, body, Duration.ZERO));
  }

  public void replySlowly(String token, Duration delay) {
    replies.put(token, new Reply(200, USER_JSON, delay));
  }

  public int requestCount() {
    return requestCount.get();
  }

  public String lastApiKey() {
    return lastApiKey.get();
  }

  public void reset() {
    replies.clear();
    requestCount.set(0);
    lastApiKey.set(null);
  }

  @Override
  public void close() {
    server.stop(0);
  }

  private void handle(HttpExchange exchange) throws IOException {
    requestCount.incrementAndGet();
    lastApiKey.set(exchange.getRequestHeaders().getFirst("apikey"));
    String authorization = exchange.getRequestHeaders().getFirst("Authorization");
    String token =
        authorization != null && authorization.startsWith("Bearer ")
            ? authorization.substring("Bearer ".length())
            : "";
    Reply reply =
        PUBLISHABLE_KEY.equals(lastApiKey.get())
            ? replies.getOrDefault(token, new Reply(401, "{\"code\":401}", Duration.ZERO))
            : new Reply(401, "{\"message\":\"Invalid API key\"}", Duration.ZERO);
    if (!reply.delay().isZero()) {
      try {
        Thread.sleep(reply.delay());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    try {
      exchange.sendResponseHeaders(reply.status(), body.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(body);
      }
    } catch (IOException e) {
      // 시간 제한으로 부른 쪽이 먼저 끊은 경우다.
    }
  }
}
