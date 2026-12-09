package com.oreumit.yuramit.global.exception;

import com.oreumit.yuramit.global.response.ErrorCode;
import com.oreumit.yuramit.global.response.ErrorResult.RemovedPlace;
import java.util.List;
import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

  private final ErrorCode errorCode;

  // PLACE_REMOVED에서만 채운다. 나머지 에러는 null이라 응답 본문에 키가 생기지 않는다.
  private final List<RemovedPlace> removedPlaces;

  public ApiException(ErrorCode errorCode) {
    this(errorCode, null);
  }

  private ApiException(ErrorCode errorCode, List<RemovedPlace> removedPlaces) {
    super(errorCode.getMessage());
    this.errorCode = errorCode;
    this.removedPlaces = removedPlaces;
  }

  public static ApiException of(ErrorCode errorCode) {
    return new ApiException(errorCode);
  }

  public static ApiException placeRemoved(List<RemovedPlace> removedPlaces) {
    return new ApiException(ErrorCode.PLACE_REMOVED, List.copyOf(removedPlaces));
  }
}
