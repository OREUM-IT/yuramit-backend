package com.oreumit.yuramit.domain.place.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "장소 목록")
public record PlaceListResponse(
    @Schema(
            description =
                "조건에 맞는 전체 장소 수. limit을 줘도 이 값은 줄지 않는다."
                    + " 거르지 않으면 active 장소 수다(합치거나 뺀 장소는 세지 않는다)",
            example = "4827")
        int count,
    @Schema(description = "장소 목록") List<PlaceResponse> places) {}
