package com.oreumit.yuramit.global.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.oreumit.yuramit.domain.itinerary.dto.ItineraryResponse;
import com.oreumit.yuramit.domain.place.dto.PlaceListResponse;
import com.oreumit.yuramit.domain.place.dto.PlaceResponse;
import com.oreumit.yuramit.global.exception.ApiException;
import com.oreumit.yuramit.global.response.ErrorCode;
import com.oreumit.yuramit.global.response.ErrorResult.RemovedPlace;
import com.oreumit.yuramit.support.DataServerStub;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DataServerClientTest {

  private DataServerStub stub;
  private DataServerClient client;

  @BeforeEach
  void setUp() {
    stub = DataServerStub.start();
    client = new DataServerClient(new DataServerProperties(stub.baseUrl(), null, null));
  }

  @AfterEach
  void tearDown() {
    stub.close();
  }

  @Test
  @DisplayName("data-server가 410으로 뺀 장소를 알리면 PLACE_REMOVED와 뺀 장소의 사유를 넘긴다")
  void mapsGoneToPlaceRemovedWithReason() {
    stub.replyFixture("POST", "/v1/itinerary", null, 410, "itinerary-removed.json");

    ApiException e =
        catchThrowableOfType(
            ApiException.class,
            () ->
                client.post(
                    "/v1/itinerary",
                    Map.of("placeIds", List.of("kdx26", "nax40")),
                    ItineraryResponse.class));

    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PLACE_REMOVED);
    assertThat(e.getRemovedPlaces())
        .containsExactly(new RemovedPlace("nax40", "충주 라이트월드", "폐장(2022년 철거)", "2026-10-04"));
  }

  @Test
  @DisplayName("410 본문을 읽지 못해도 PLACE_REMOVED로 넘기고 뺀 장소 목록만 비운다")
  void mapsUnreadableGoneToPlaceRemoved() {
    stub.reply("POST", "/v1/itinerary", 410, "text/plain", "Gone");

    ApiException e =
        catchThrowableOfType(
            ApiException.class,
            () ->
                client.post(
                    "/v1/itinerary",
                    Map.of("placeIds", List.of("nax40")),
                    ItineraryResponse.class));

    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PLACE_REMOVED);
    assertThat(e.getRemovedPlaces()).isEmpty();
  }

  @Test
  @DisplayName("410이 아닌 4xx는 지금처럼 INVALID_INPUT_VALUE로 넘긴다")
  void mapsOtherClientErrorsToInvalidInput() {
    stub.reply(
        "POST", "/v1/itinerary", 404, "application/json", "{\"detail\":\"없는 장소 id: zzz999\"}");

    ApiException e =
        catchThrowableOfType(
            ApiException.class,
            () ->
                client.post(
                    "/v1/itinerary",
                    Map.of("placeIds", List.of("zzz999")),
                    ItineraryResponse.class));

    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
    assertThat(e.getRemovedPlaces()).isNull();
  }

  @Test
  @DisplayName("장소 v2 필드를 받고, 응답에 없는 필드(origin 등)가 와도 실패하지 않는다")
  void readsPlaceV2Fields() {
    stub.replyFixture("GET", "/v1/places", null, 200, "places-v2.json");

    PlaceListResponse response =
        client.get("/v1/places", Map.of("course", "rescene-route"), PlaceListResponse.class);

    assertThat(response.count()).isEqualTo(33);
    PlaceResponse place = response.places().getFirst();
    assertThat(place.id()).isEqualTo("gj1");
    assertThat(place.status()).isEqualTo("active");
    assertThat(place.aliasOf()).isNull();
    assertThat(place.macro()).isEqualTo("daegyeong");
    assertThat(place.pickCity()).isEqualTo("경주");
    assertThat(place.signgu()).isEqualTo("47130");
    assertThat(place.nameZh()).isEqualTo("孝友堂");
    assertThat(place.nameJa()).isEqualTo("孝友堂");
    assertThat(place.contentId()).isNull();
    assertThat(place.courses().getFirst().courseId()).isEqualTo("rescene-route");
  }

  @Test
  @DisplayName("일정 응답의 resolvedIds와 duplicateIds를 받는다")
  void readsItineraryAliasFields() {
    stub.replyFixture("POST", "/v1/itinerary", null, 200, "itinerary-resolved.json");

    ItineraryResponse response =
        client.post(
            "/v1/itinerary",
            Map.of("placeIds", List.of("nax701", "kdx26")),
            ItineraryResponse.class);

    assertThat(response.resolvedIds()).containsExactlyEntriesOf(Map.of("nax701", "kdx26"));
    assertThat(response.duplicateIds()).containsExactly("kdx26");
    assertThat(response.schedule().getFirst().placeId()).isEqualTo("kdx26");
  }
}
