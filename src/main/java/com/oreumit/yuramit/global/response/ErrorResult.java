package com.oreumit.yuramit.global.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.http.ResponseEntity;

@Schema(description = "공통 에러 응답 포맷")
public record ErrorResult(
    @Schema(description = "커스텀 코드", example = "RESOURCE_NOT_FOUND") String code,
    @Schema(description = "에러 메시지", example = "요청한 리소스를 찾을 수 없습니다.") String message,
    // PLACE_REMOVED 전용 필드. 다른 에러에는 키 자체가 없다 (docs/error-code.md).
    @Schema(description = "PLACE_REMOVED일 때만 있다. 요청에 든 장소 중 뺀 장소와 사유. 부른 쪽은 이 id만 빼고 다시 부른다")
        @JsonInclude(JsonInclude.Include.NON_NULL)
        List<RemovedPlace> removedPlaces) {

  public static ResponseEntity<ErrorResult> of(ErrorCode errorCode) {
    return of(errorCode, null);
  }

  public static ResponseEntity<ErrorResult> of(
      ErrorCode errorCode, List<RemovedPlace> removedPlaces) {
    ErrorResult body = new ErrorResult(errorCode.getCode(), errorCode.getMessage(), removedPlaces);
    return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
  }

  // data-server가 410과 함께 주는 묘비 한 줄. 필드 이름은 data-server 응답과 같다.
  @Schema(description = "뺀 장소")
  public record RemovedPlace(
      @Schema(description = "장소 식별자", example = "nax40") String id,
      @Schema(description = "이름(한국어)", example = "충주 라이트월드") String nameKo,
      @Schema(description = "뺀 사유", example = "폐장(2022년 철거)") String reason,
      @Schema(description = "뺀 날짜", example = "2026-10-04") String removedAt) {}
}
