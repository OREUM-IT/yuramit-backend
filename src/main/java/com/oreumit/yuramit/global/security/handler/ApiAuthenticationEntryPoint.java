package com.oreumit.yuramit.global.security.handler;

import com.oreumit.yuramit.global.response.ErrorCode;
import com.oreumit.yuramit.global.response.ErrorResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

// 인증 실패 응답. 서블릿 필터에서 끝나 GlobalExceptionHandler까지 오지 않으므로 여기서 만든다.
// - 토큰이 없거나 Supabase가 거절했다 → 401 AUTH_TOKEN_INVALID
// - 토큰이 맞는지 확인하지 못했다(설정 없음·시간 초과·5xx) → 503 AUTH_SERVER_UNAVAILABLE
//   OpaqueTokenAuthenticationProvider가 이 경우를 AuthenticationServiceException으로 바꿔 준다.
@Slf4j
@Component
@RequiredArgsConstructor
public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private final ObjectMapper objectMapper;

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {

    ErrorCode errorCode =
        authException instanceof AuthenticationServiceException
            ? ErrorCode.AUTH_SERVER_UNAVAILABLE
            : ErrorCode.AUTH_TOKEN_INVALID;

    // 예외 메시지에는 토큰이 실리지 않는다 (SupabaseTokenIntrospector).
    log.warn(
        "[인증 실패] uri={}, code={}, message={}",
        request.getRequestURI(),
        errorCode.getCode(),
        authException.getMessage());

    response.setStatus(errorCode.getHttpStatus().value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());

    ErrorResult body = ErrorResult.of(errorCode).getBody();
    response.getWriter().write(objectMapper.writeValueAsString(body));
    response.getWriter().flush();
  }
}
