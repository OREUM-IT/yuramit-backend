package com.oreumit.yuramit.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SupabasePropertiesTest {

  @Test
  @DisplayName("https 프로젝트 주소는 끝의 슬래시를 뗀 origin으로 받는다")
  void acceptsHttpsOrigin() {
    assertThat(SupabaseProperties.parseOrigin(" https://abcd.supabase.co/ "))
        .isEqualTo("https://abcd.supabase.co");
    assertThat(SupabaseProperties.parseOrigin("http://127.0.0.1:54321"))
        .isEqualTo("http://127.0.0.1:54321");
    assertThat(SupabaseProperties.parseOrigin("http://localhost:54321"))
        .isEqualTo("http://localhost:54321");
  }

  @Test
  @DisplayName("http 원격 주소나 경로·쿼리·계정 정보가 붙은 주소는 받지 않는다")
  void rejectsUnsafeUrls() {
    assertThat(SupabaseProperties.parseOrigin(null)).isNull();
    assertThat(SupabaseProperties.parseOrigin("")).isNull();
    assertThat(SupabaseProperties.parseOrigin("abcd.supabase.co")).isNull();
    assertThat(SupabaseProperties.parseOrigin("http://abcd.supabase.co")).isNull();
    assertThat(SupabaseProperties.parseOrigin("https://abcd.supabase.co/auth/v1")).isNull();
    assertThat(SupabaseProperties.parseOrigin("https://abcd.supabase.co?x=1")).isNull();
    assertThat(SupabaseProperties.parseOrigin("https://abcd.supabase.co#x")).isNull();
    assertThat(SupabaseProperties.parseOrigin("https://user:pw@abcd.supabase.co")).isNull();
    assertThat(SupabaseProperties.parseOrigin("ftp://abcd.supabase.co")).isNull();
  }

  @Test
  @DisplayName("키가 없거나 secret 키이면 인증 설정이 없는 것으로 본다")
  void rejectsMissingOrSecretKey() {
    String url = "https://abcd.supabase.co";

    assertThat(new SupabaseProperties(url, "sb_publishable_abc", null, null, null).connection())
        .isPresent();
    assertThat(new SupabaseProperties(url, " ", null, null, null).connection()).isEmpty();
    assertThat(new SupabaseProperties(url, "sb_secret_abc", null, null, null).connection())
        .isEmpty();
    assertThat(new SupabaseProperties(url, "has space", null, null, null).connection()).isEmpty();
    assertThat(new SupabaseProperties(null, "sb_publishable_abc", null, null, null).connection())
        .isEmpty();
  }
}
