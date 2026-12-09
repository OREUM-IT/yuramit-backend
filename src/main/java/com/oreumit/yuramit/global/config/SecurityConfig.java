package com.oreumit.yuramit.global.config;

import com.oreumit.yuramit.global.security.CorsProperties;
import com.oreumit.yuramit.global.security.SupabaseProperties;
import com.oreumit.yuramit.global.security.service.SupabaseTokenIntrospector;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

// 인증은 오름잇(oreumit) Supabase access token으로 한다. 이 서버는 계정을 만들거나 토큰을 발급하지 않는다.
// 토큰은 SupabaseTokenIntrospector가 Supabase Auth 서버에 물어서 확인한다 (docs/security.md).
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({CorsProperties.class, SupabaseProperties.class})
public class SecurityConfig {

  // 메서드를 가리지 않고 연다. 예전부터 이렇게 열어 둔 경로라 그대로 둔다.
  private static final String[] PUBLIC_PATHS = {
    "/health",
    "/swagger-ui/**",
    "/swagger-ui.html",
    "/v3/api-docs/**",
    // 장소·분석 데이터는 로그인 없이 본다. 개인정보가 없고 화면 첫 진입에 필요하다.
    "/api/v1/places",
    "/api/v1/courses",
    "/api/v1/tfi",
    "/api/v1/staytime",
    "/api/v1/personas"
  };

  private static final String[] PUBLIC_POST_PATHS = {"/api/v1/recommend", "/api/v1/itinerary"};

  // 로그인 없이 부르는 요청. 인가에서 열고, Authorization 헤더가 붙어 와도 토큰을 확인하지 않는다.
  // 공개 API는 로그인 회원을 쓰지 않으므로, Supabase가 멎거나 토큰이 만료돼도 공개 API는 계속 응답한다.
  private static final RequestMatcher PUBLIC_REQUESTS = publicRequests();

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      AuthenticationEntryPoint authenticationEntryPoint,
      AccessDeniedHandler accessDeniedHandler,
      SupabaseTokenIntrospector supabaseTokenIntrospector,
      CorsConfigurationSource corsConfigurationSource)
      throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .cors(cors -> cors.configurationSource(corsConfigurationSource))
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth -> auth.requestMatchers(PUBLIC_REQUESTS).permitAll().anyRequest().authenticated())
        .exceptionHandling(
            handling ->
                handling
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
        .oauth2ResourceServer(
            oauth2 ->
                oauth2
                    .bearerTokenResolver(bearerTokenResolver())
                    .opaqueToken(opaque -> opaque.introspector(supabaseTokenIntrospector))
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler)
                    .withObjectPostProcessor(failuresToEntryPoint(authenticationEntryPoint)));
    return http.build();
  }

  @Bean
  public CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
    CorsConfiguration config = new CorsConfiguration();
    // setAllowedOrigins 는 정확히 일치하는 주소만 받는다. Vercel 미리보기 배포는 PR마다
    // 주소가 새로 생겨서 미리 적어둘 수 없으므로 와일드카드를 쓸 수 있는 쪽을 쓴다.
    // 평범한 주소를 넣어도 그대로 동작한다.
    config.setAllowedOriginPatterns(corsProperties.allowedOrigins());
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
    config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", config);
    return source;
  }

  private static BearerTokenResolver bearerTokenResolver() {
    DefaultBearerTokenResolver resolver = new DefaultBearerTokenResolver();
    return request -> PUBLIC_REQUESTS.matches(request) ? null : resolver.resolve(request);
  }

  // BearerTokenAuthenticationFilter의 기본 실패 처리는 AuthenticationServiceException(Supabase 장애·
  // 설정 없음)을 다시 던져 500이 된다. 모든 인증 실패를 진입점으로 보내 401/503 JSON으로 답하게 한다.
  private static ObjectPostProcessor<BearerTokenAuthenticationFilter> failuresToEntryPoint(
      AuthenticationEntryPoint authenticationEntryPoint) {
    return new ObjectPostProcessor<>() {
      @Override
      public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {
        filter.setAuthenticationFailureHandler(authenticationEntryPoint::commence);
        return filter;
      }
    };
  }

  private static RequestMatcher publicRequests() {
    List<RequestMatcher> matchers = new ArrayList<>();
    for (String path : PUBLIC_PATHS) {
      matchers.add(PathPatternRequestMatcher.pathPattern(path));
    }
    for (String path : PUBLIC_POST_PATHS) {
      matchers.add(PathPatternRequestMatcher.pathPattern(HttpMethod.POST, path));
    }
    return new OrRequestMatcher(matchers);
  }
}
