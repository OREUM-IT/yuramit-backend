package com.oreumit.yuramit.domain.itinerary.controller;

import com.oreumit.yuramit.domain.itinerary.dto.ItineraryRequest;
import com.oreumit.yuramit.domain.itinerary.dto.ItineraryResponse;
import com.oreumit.yuramit.global.annotation.ApiErrorCodeExamples;
import com.oreumit.yuramit.global.client.DataServerClient;
import com.oreumit.yuramit.global.response.ApiResult;
import com.oreumit.yuramit.global.response.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Itinerary", description = "일정표 API")
@RestController
@RequestMapping("/api/v1/itinerary")
@RequiredArgsConstructor
public class ItineraryController {

  private final DataServerClient dataServerClient;

  @Operation(
      summary = "일정표 생성",
      description =
          "코스나 장소 목록을 일자별 도착·출발 시각으로 만든다."
              + " 시간이 모자라 빠진 장소는 dropped 로 알려준다."
              + " 도착 전에 문을 닫는 곳은 해당 칸의 closesBefore 가 true 다."
              + " placeIds 에 장소 정본에서 뺀 장소가 있으면 410 PLACE_REMOVED 와 removedPlaces(id·사유)를 준다."
              + " 그 id 만 빼고 다시 부르면 된다.")
  @ApiErrorCodeExamples({
    ErrorCode.INVALID_INPUT_VALUE,
    ErrorCode.PLACE_REMOVED,
    ErrorCode.DATA_SERVER_UNAVAILABLE
  })
  @PostMapping
  public ResponseEntity<ApiResult<ItineraryResponse>> createItinerary(
      @Valid @RequestBody ItineraryRequest request) {
    return ApiResult.success(
        dataServerClient.post("/v1/itinerary", request, ItineraryResponse.class));
  }
}
