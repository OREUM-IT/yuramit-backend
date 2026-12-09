package com.oreumit.yuramit.global.client;

import com.oreumit.yuramit.global.exception.ApiException;
import com.oreumit.yuramit.global.response.ErrorCode;
import com.oreumit.yuramit.global.response.ErrorResult.RemovedPlace;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// data-server 호출 창구. 응답 타입은 부르는 쪽(도메인)이 정한다.
@Component
public class DataServerClient {

  private static final Logger log = LoggerFactory.getLogger(DataServerClient.class);

  private final RestClient restClient;

  public DataServerClient(DataServerProperties properties) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(properties.connectTimeout());
    factory.setReadTimeout(properties.readTimeout());
    this.restClient =
        RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
  }

  public <T> T get(String path, Map<String, String> query, Class<T> type) {
    return call(
        path,
        () ->
            restClient
                .get()
                .uri(
                    uriBuilder -> {
                      uriBuilder.path(path);
                      // 값이 없는 파라미터는 붙이지 않는다. data-server는 생략하면 전체를 준다.
                      query.forEach(
                          (key, value) -> {
                            if (value != null && !value.isBlank()) {
                              uriBuilder.queryParam(key, value);
                            }
                          });
                      return uriBuilder.build();
                    })
                .retrieve()
                .body(type));
  }

  public <T> T post(String path, Object body, Class<T> type) {
    return call(path, () -> restClient.post().uri(path).body(body).retrieve().body(type));
  }

  private <T> T call(String path, java.util.function.Supplier<T> request) {
    try {
      T body = request.get();
      if (body == null) {
        throw ApiException.of(ErrorCode.DATA_SERVER_UNAVAILABLE);
      }
      return body;
    } catch (HttpClientErrorException.Gone e) {
      // data-server는 장소 정본에서 뺀 장소(removed)에만 410을 준다. 원장에 있는 id라
      // 잘못 보낸 값(400)과 다르다. 부른 쪽이 그 장소만 빼고 다시 부를 수 있게 사유를 넘긴다.
      List<RemovedPlace> removed = readRemovedPlaces(e);
      log.warn("[뺀 장소] path={}, ids={}", path, removed.stream().map(RemovedPlace::id).toList());
      throw ApiException.placeRemoved(removed);
    } catch (HttpClientErrorException e) {
      // 4xx는 보낸 값이 잘못됐다는 뜻이다. 서버가 죽은 것처럼 알리면 원인을 못 찾는다.
      log.warn("data-server가 요청을 거절: {} {}", path, e.getResponseBodyAsString());
      throw ApiException.of(ErrorCode.INVALID_INPUT_VALUE);
    } catch (HttpMessageConversionException e) {
      // 닿기는 했는데 응답 모양이 우리 DTO와 다르다. 연결 문제로 읽으면 엉뚱한 데를 뒤지게 된다.
      log.error("data-server 응답을 읽지 못함(DTO 불일치): {}", path, e);
      throw ApiException.of(ErrorCode.DATA_SERVER_UNAVAILABLE);
    } catch (RestClientException e) {
      // 주소·포트·보안그룹 문제인지 data-server 자체 오류인지는 로그로만 남기고
      // 클라이언트에는 같은 코드로 내려준다.
      log.error("data-server 호출 실패: {}", path, e);
      throw ApiException.of(ErrorCode.DATA_SERVER_UNAVAILABLE);
    }
  }

  // 410 본문을 읽지 못해도 410의 뜻은 하나뿐이라 PLACE_REMOVED로 넘기고, 목록만 비운다.
  private List<RemovedPlace> readRemovedPlaces(HttpClientErrorException e) {
    try {
      GoneBody body = e.getResponseBodyAs(GoneBody.class);
      if (body != null && body.detail() != null && body.detail().removed() != null) {
        return body.detail().removed().stream().filter(Objects::nonNull).toList();
      }
    } catch (RuntimeException conversionFailure) {
      log.warn("[뺀 장소] 410 본문을 읽지 못함, cause={}", conversionFailure.getClass().getSimpleName());
    }
    return List.of();
  }

  // FastAPI HTTPException(410, {...}) 본문: {"detail": {"message": ..., "removed": [...]}}
  record GoneBody(GoneDetail detail) {}

  record GoneDetail(String message, List<RemovedPlace> removed) {}
}
