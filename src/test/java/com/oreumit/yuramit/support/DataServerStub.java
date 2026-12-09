package com.oreumit.yuramit.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// 테스트용 가짜 data-server. 진짜 HTTP로 답하므로 RestClient의 상태 코드 처리와 본문 변환을 그대로 탄다.
// 응답 본문은 src/test/resources/data-server/ 의 파일을 쓴다. 실제 data-server(yuramit-data)가 준 응답이다.
public final class DataServerStub implements AutoCloseable {

  private static final String JSON = "application/json";

  private final HttpServer server;
  private final List<Rule> rules = new CopyOnWriteArrayList<>();

  private record Rule(String method, String path, String bodyContains, Reply reply) {}

  private record Reply(int status, String contentType, byte[] body) {}

  private DataServerStub(HttpServer server) {
    this.server = server;
  }

  public static DataServerStub start() {
    try {
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      DataServerStub stub = new DataServerStub(server);
      server.createContext("/", stub::handle);
      server.start();
      return stub;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  // bodyContains가 null이 아니면 요청 본문에 그 문자열이 있을 때만 답한다. 먼저 넣은 규칙이 이긴다.
  public void replyFixture(
      String method, String path, String bodyContains, int status, String fixture) {
    rules.add(new Rule(method, path, bodyContains, new Reply(status, JSON, fixture(fixture))));
  }

  public void reply(String method, String path, int status, String contentType, String body) {
    rules.add(
        new Rule(
            method,
            path,
            null,
            new Reply(status, contentType, body.getBytes(StandardCharsets.UTF_8))));
  }

  @Override
  public void close() {
    server.stop(0);
  }

  private void handle(HttpExchange exchange) throws IOException {
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    Reply reply =
        rules.stream()
            .filter(rule -> rule.method().equals(exchange.getRequestMethod()))
            .filter(rule -> rule.path().equals(exchange.getRequestURI().getPath()))
            .filter(rule -> rule.bodyContains() == null || body.contains(rule.bodyContains()))
            .map(Rule::reply)
            .findFirst()
            .orElse(new Reply(500, "text/plain", "no stub".getBytes(StandardCharsets.UTF_8)));
    exchange.getResponseHeaders().set("Content-Type", reply.contentType());
    exchange.sendResponseHeaders(reply.status(), reply.body().length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(reply.body());
    }
  }

  private static byte[] fixture(String name) {
    try (InputStream in = DataServerStub.class.getResourceAsStream("/data-server/" + name)) {
      if (in == null) {
        throw new IllegalArgumentException("테스트 응답 파일이 없다: " + name);
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
