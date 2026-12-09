package com.oreumit.yuramit.domain.itinerary.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

@Schema(description = "일자별 도착·출발 시각")
public record ItineraryResponse(
    @Schema(description = "코스 식별자", example = "kings-warden-route") String courseId,
    @Schema(
            description = "placeIds로 준 합친 옛 id → 남긴 id. 일정의 placeId는 남긴 id로 나온다. 없으면 빈 객체",
            example = "{\"nax701\": \"kdx26\"}")
        Map<String, String> resolvedIds,
    @Schema(
            description =
                "풀린 id(옛 id를 남긴 id로 푼 뒤) 기준으로 앞 장소와 같아 뺀 placeIds 값(준 순서)."
                    + " 같은 id를 두 번 준 경우도 들어간다. 같은 장소는 처음 자리에만 들른다. 없으면 빈 배열",
            example = "[\"kdx26\"]")
        List<String> duplicateIds,
    @Schema(description = "여행 일수", example = "1") Integer days,
    @Schema(description = "이동수단", example = "transit") String mode,
    @Schema(description = "하루에 쓸 수 있는 시간(분). 일차 순서다", example = "[600]") List<Integer> dayWindows,
    @Schema(description = "동선을 다시 짰는지") Boolean reordered,
    @Schema(description = "일정에 넣은 장소 수", example = "5") Integer placed,
    @Schema(description = "시간이 모자라 뺀 장소 수. 0보다 크면 화면에서 알린다", example = "0") Integer dropped,
    @Schema(description = "합계") ItineraryTotalsResponse totals,
    @Schema(description = "일정표") List<ItineraryStopResponse> schedule) {}
