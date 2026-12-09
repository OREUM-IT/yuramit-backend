package com.oreumit.yuramit.domain.user.dto;

import com.oreumit.yuramit.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "내 정보 응답. 오름잇(oreumit) 계정 정보다")
public record UserMeResponse(
    @Schema(
            description = "오름잇 Supabase 사용자 ID(uuid)",
            example = "3f6c1a52-8e0b-4c1d-9a7e-2b5d4f8c9e01")
        String id,
    @Schema(
            description = "이메일. 카카오·네이버 등 소셜 회원은 없을 수 있다",
            example = "user@example.com",
            nullable = true)
        String email,
    @Schema(
            description = "닉네임(user_metadata.oreum_profile.nickname). 없으면 null",
            example = "홍길동",
            nullable = true)
        String nickname,
    @Schema(description = "연결된 로그인 수단", example = "[\"email\", \"kakao\"]")
        List<String> providers) {

  public static UserMeResponse from(UserPrincipal principal) {
    return new UserMeResponse(
        principal.id(), principal.email(), principal.nickname(), principal.providers());
  }
}
