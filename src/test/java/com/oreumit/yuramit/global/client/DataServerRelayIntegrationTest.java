package com.oreumit.yuramit.global.client;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oreumit.yuramit.TestcontainersConfiguration;
import com.oreumit.yuramit.support.DataServerStub;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

// 컨트롤러 → DataServerClient → (가짜) data-server → GlobalExceptionHandler까지 한 번에 탄다.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DataServerRelayIntegrationTest {

  private static final DataServerStub STUB = DataServerStub.start();

  static {
    STUB.replyFixture("POST", "/v1/itinerary", "nax40", 410, "itinerary-removed.json");
    STUB.replyFixture("POST", "/v1/itinerary", "nax701", 200, "itinerary-resolved.json");
    STUB.replyFixture("GET", "/v1/places", null, 200, "places-v2.json");
    STUB.reply("GET", "/v1/tfi", 404, "application/json", "{\"detail\":\"TFI가 없는 지역입니다: 없는곳\"}");
  }

  @Autowired private MockMvc mockMvc;

  @DynamicPropertySource
  static void dataServer(DynamicPropertyRegistry registry) {
    registry.add("data-server.base-url", STUB::baseUrl);
  }

  @AfterAll
  static void stopStub() {
    STUB.close();
  }

  @Test
  @DisplayName("일정에 뺀 장소가 있으면 410 PLACE_REMOVED와 뺀 장소의 id·사유를 준다")
  void returnsGoneWithRemovedPlaces() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/itinerary")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeIds\":[\"kdx26\",\"nax40\"]}"))
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("PLACE_REMOVED"))
        .andExpect(jsonPath("$.message").value("더 이상 안내하지 않는 장소가 들어 있습니다."))
        .andExpect(jsonPath("$.removedPlaces.length()").value(1))
        .andExpect(jsonPath("$.removedPlaces[0].id").value("nax40"))
        .andExpect(jsonPath("$.removedPlaces[0].nameKo").value("충주 라이트월드"))
        .andExpect(jsonPath("$.removedPlaces[0].reason").value("폐장(2022년 철거)"))
        .andExpect(jsonPath("$.removedPlaces[0].removedAt").value("2026-10-04"));
  }

  @Test
  @DisplayName("합친 옛 id로 만든 일정은 resolvedIds와 duplicateIds를 그대로 넘긴다")
  void relaysResolvedIds() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/itinerary")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeIds\":[\"nax701\",\"kdx26\"]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.resolvedIds.nax701").value("kdx26"))
        .andExpect(jsonPath("$.data.duplicateIds[0]").value("kdx26"))
        .andExpect(jsonPath("$.data.schedule[0].placeId").value("kdx26"));
  }

  @Test
  @DisplayName("장소 목록은 v2 필드를 넘기고 PlaceResponse에 없는 필드는 내보내지 않는다")
  void relaysPlaceV2Fields() throws Exception {
    mockMvc
        .perform(get("/api/v1/places").param("course", "rescene-route"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.count").value(33))
        .andExpect(jsonPath("$.data.places[0].id").value("gj1"))
        .andExpect(jsonPath("$.data.places[0].status").value("active"))
        .andExpect(jsonPath("$.data.places[0].macro").value("daegyeong"))
        .andExpect(jsonPath("$.data.places[0].pickCity").value("경주"))
        .andExpect(jsonPath("$.data.places[0].signgu").value("47130"))
        .andExpect(jsonPath("$.data.places[0].nameZh").value("孝友堂"))
        .andExpect(jsonPath("$.data.places[0].nameJa").value("孝友堂"))
        .andExpect(jsonPath("$.data.places[0].aliasOf").isEmpty())
        .andExpect(jsonPath("$.data.places[0].contentId").isEmpty())
        .andExpect(jsonPath("$.data.places[0].origin").doesNotExist());
  }

  @Test
  @DisplayName("다른 에러 응답에는 removedPlaces 키가 없다")
  void omitsRemovedPlacesForOtherErrors() throws Exception {
    mockMvc
        .perform(get("/api/v1/tfi").param("region", "없는곳"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
        // doesNotExist()는 값이 null이어도 통과한다. 키가 아예 없는지를 직접 본다.
        .andExpect(jsonPath("$", not(hasKey("removedPlaces"))));
  }
}
