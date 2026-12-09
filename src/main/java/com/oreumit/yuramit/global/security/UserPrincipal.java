package com.oreumit.yuramit.global.security;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;

// 오름잇 Supabase가 확인해 준 로그인 회원. 토큰 원문은 담지 않는다.
// 권한(Role)은 두지 않는다. 관리자 전용 API가 없어서다 (docs/security.md '권한').
public record UserPrincipal(
    // Supabase 사용자 id(uuid, 소문자). 오름잇·유람잇 웹·앱과 같은 값이다.
    String id,
    // 카카오·네이버 등 소셜 회원은 없을 수 있다.
    @Nullable String email,
    // user_metadata.oreum_profile.nickname. 없으면 null.
    @Nullable String nickname,
    // 연결된 로그인 수단(email · google · kakao · custom:naver …). 중복 없이 나온 순서.
    List<String> providers)
    implements OAuth2AuthenticatedPrincipal {

  public UserPrincipal {
    providers = List.copyOf(providers);
  }

  @Override
  public Map<String, Object> getAttributes() {
    Map<String, Object> attributes = new LinkedHashMap<>();
    attributes.put("sub", id);
    if (email != null) {
      attributes.put("email", email);
    }
    if (nickname != null) {
      attributes.put("nickname", nickname);
    }
    attributes.put("providers", providers);
    return attributes;
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of();
  }

  @Override
  public String getName() {
    return id;
  }
}
