package com.oreumit.yuramit.domain.user.controller;

import com.oreumit.yuramit.domain.user.dto.UserMeResponse;
import com.oreumit.yuramit.global.annotation.ApiErrorCodeExamples;
import com.oreumit.yuramit.global.response.ApiResult;
import com.oreumit.yuramit.global.response.ErrorCode;
import com.oreumit.yuramit.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "User", description = "사용자 API")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

  // 계정은 오름잇 Supabase에 있다. 이 서버 DB를 읽지 않고 확인된 토큰의 회원 정보를 그대로 돌려준다.
  @Operation(summary = "내 정보 조회", description = "오름잇 Supabase access token의 주인(오름잇 계정) 정보를 반환한다.")
  @ApiErrorCodeExamples({ErrorCode.AUTH_TOKEN_INVALID, ErrorCode.AUTH_SERVER_UNAVAILABLE})
  @GetMapping("/me")
  public ResponseEntity<ApiResult<UserMeResponse>> getMe(
      @AuthenticationPrincipal UserPrincipal principal) {
    return ApiResult.success(UserMeResponse.from(principal));
  }
}
