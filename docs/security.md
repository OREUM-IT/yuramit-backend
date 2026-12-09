# 인증

**유람잇 계정은 오름잇(oreumit) Supabase 계정이다.** 이 서버는 계정을 만들거나 토큰을 발급하지 않는다.
웹(`yuramit-web`)과 Android 앱이 오름잇 Supabase로 로그인하고, 받은 access token을 이 서버에 그대로 보낸다.
이 서버는 그 토큰을 오름잇 Supabase Auth 서버에 물어서 확인한다.

| 하는 일 | 위치 |
|---|---|
| 토큰 확인 | `global/security/service/SupabaseTokenIntrospector` |
| 설정(주소·키·시간 제한·캐시) | `global/security/SupabaseProperties` |
| 인가·공개 경로 | `global/config/SecurityConfig` |
| 401/503·403 응답 | `global/security/handler` |

## 엔드포인트

| 메서드 | 경로 | 인증 |
|---|---|---|
| GET | `/api/v1/users/me` | 오름잇 Supabase access token |

공개 엔드포인트를 추가할 때는 `SecurityConfig`의 `PUBLIC_PATHS` / `PUBLIC_POST_PATHS`에 넣는다.
`PUBLIC_POST_PATHS`는 POST만 연다. `PUBLIC_PATHS`는 메서드를 가리지 않고 연다(예전부터 열어 둔 경로).
새 경로는 메서드를 구분해서 등록한다. 경로만 열면 같은 경로의 다른 메서드까지 열린다.

**공개 경로에서는 토큰을 확인하지 않는다.** `Authorization` 헤더가 붙어 와도 무시한다.
공개 API는 로그인 회원을 쓰지 않으므로, Supabase가 멎거나 토큰이 만료돼도 공개 API는 계속 응답한다.

### 걷어낸 엔드포인트 (2026-12)

자체 계정을 쓰던 아래 API는 지웠다. 이제 공개 경로가 아니므로 부르면 401이다.

| 메서드 | 경로 |
|---|---|
| POST | `/api/v1/auth/signup` · `/api/v1/auth/login` · `/api/v1/auth/kakao` · `/api/v1/auth/reissue` · `/api/v1/auth/logout` |

카카오 로그인 안내(`docs/kakao-login.md`)와 `KAKAO_APP_ID`·`JWT_SECRET` 설정도 함께 지웠다.
카카오·구글 등 소셜 로그인은 오름잇 Supabase의 provider가 맡는다.

**옛 웹 배포(`OREUM-IT/yuramit-frontend`, `tour-navigator.vercel.app`)가 이 API로 로그인했다.**
이 변경을 배포하면 그 배포의 로그인·회원가입은 동작하지 않는다. 팀이 받아들인 결정이다.
그 배포의 공개 화면(장소·분석·일정)은 공개 API만 쓰므로 그대로 동작한다.

## 토큰 확인

`Authorization: Bearer <오름잇 Supabase access token>`으로 보낸다.
`SupabaseTokenIntrospector`가 요청마다(캐시가 없으면) 다음을 부른다.

```http
GET {SUPABASE_URL}/auth/v1/user
apikey: {SUPABASE_PUBLISHABLE_KEY}
Authorization: Bearer <토큰>
```

- 토큰을 직접 풀어 서명을 확인하지 않는다. Supabase Auth가 확인한 결과만 믿는다.
  오름잇 백엔드(`requireMember`)와 `yuramit-web`(travel-cloud)도 같은 방식이다
- Spring Security의 `oauth2ResourceServer().opaqueToken()`에 이 introspector를 넣었다
- 시간 제한은 연결 3초, 응답 5초(`supabase.connect-timeout` / `supabase.read-timeout`).
  리다이렉트는 따라가지 않는다. 응답 본문은 64KB까지만 읽는다
- 응답의 `id`가 uuid가 아니면 확인하지 못한 것으로 본다(503)
- 토큰이 8192자를 넘으면 부르지 않고 401로 거절한다
- **토큰 원문을 로그·예외 메시지에 남기지 않는다.** 캐시 키도 SHA-256 해시다

### 설정

| 환경변수 | 내용 |
|---|---|
| `SUPABASE_URL` | 오름잇 Supabase 프로젝트 주소. `https://<ref>.supabase.co` |
| `SUPABASE_PUBLISHABLE_KEY` | 오름잇 Supabase publishable 키(공개용 키) |

- 주소는 `https`이고 경로·쿼리·계정 정보가 없어야 한다(로컬 가짜 서버만 `http://localhost` · `127.0.0.1`).
  `yuramit-web`의 `parseSupabaseUrl`과 같은 규칙이다
- 키는 `sb_publishable_...`(또는 옛 anon 키)를 쓴다. `sb_secret_...`은 RLS를 건너뛰는 서버 전용 키라 받지 않는다
- 두 값은 공개용이지만 코드와 문서에 적지 않고 환경변수에서만 읽는다
- 키가 형식은 맞는데 다른 프로젝트의 키면 Supabase가 401을 주므로 **모든 토큰이 401**이 된다.
  배포 후 로그인한 회원이 전부 401을 받으면 두 값이 같은 오름잇 프로젝트의 것인지 먼저 본다
- **값이 없거나 형식이 틀려도 앱은 뜬다.** 기동할 때 경고 로그를 남기고(값은 남기지 않는다),
  공개 API는 그대로, 토큰을 실은 보호 API 요청만 503 `AUTH_SERVER_UNAVAILABLE`로 거절한다

### 캐시

확인에 성공한 토큰만 인스턴스 메모리에 잠깐 둔다.

- 유효 시간은 `supabase.cache-ttl`(기본 60초)과 **토큰의 `exp` 중 이른 쪽**이다.
  `exp`를 읽지 못하는 토큰은 캐시하지 않는다. `0s`면 캐시하지 않는다
- 401·503 같은 **실패는 캐시하지 않는다.** 다음 요청이 다시 물어본다
- 최대 1000개. 차면 만료된 것을 지우고, 그래도 차 있으면 새로 넣지 않는다
- 감수하는 것: 오름잇에서 로그아웃하거나 세션이 끊겨도 이 서버는 최대 60초 동안 그 토큰을 받아들인다.
  Supabase access token 자체가 `exp`(기본 1시간)까지 서명상 유효하므로, 이 60초가 새로 여는 위험은 작다.
  즉시 끊어야 하는 기능이 생기면 `cache-ttl`을 `0s`로 둔다
- 닉네임·이메일을 바꾸면 `/users/me`에 최대 60초 늦게 반영된다

## 인증 실패 응답

**`GlobalExceptionHandler`는 인증 실패를 잡지 못한다.**
인증은 서블릿 필터에서 끝나고, 예외가 `@RestControllerAdvice`까지 오지 않는다.

| 상황 | 응답 |
|---|---|
| 토큰 없음, 형식이 틀림, Supabase가 4xx로 거절(만료·위조·로그아웃) | 401 `AUTH_TOKEN_INVALID` |
| 설정 없음, Supabase 시간 초과·연결 실패·5xx·429, 모양이 다른 응답 | 503 `AUTH_SERVER_UNAVAILABLE` |
| 권한 부족 | 403 `AUTH_FORBIDDEN` |

- 503을 401과 나눈 이유: 토큰 탓이 아니다. FE는 401이면 다시 로그인시키고,
  503이면 로그인 상태를 지우지 않고 잠시 후 다시 시도한다. 오름잇 `requireMember`도 5xx를 503으로 답한다
- 401·503은 `ApiAuthenticationEntryPoint`, 403은 `CustomAccessDeniedHandler`가 응답을 직접 만든다.
  `BearerTokenAuthenticationFilter`의 기본 실패 처리는 503 쪽 예외(`AuthenticationServiceException`)를
  다시 던져 500을 만든다. `SecurityConfig`가 모든 실패를 진입점으로 보내도록 바꿔 둔다
- 두 핸들러는 `ErrorResult`를 직렬화해서 쓴다. 컨트롤러를 타는 에러와 본문 형식이 같다
- 인증 에러의 응답 형식을 바꿀 일이 생기면 이 두 곳과 `GlobalExceptionHandler`를 함께 고친다

## 컨트롤러에서 로그인 사용자 꺼내기

```java
public ResponseEntity<ApiResult<Xxx>> handler(@AuthenticationPrincipal UserPrincipal principal) {
  String userId = principal.id(); // 오름잇 Supabase 사용자 id(uuid, 소문자)
}
```

`UserPrincipal`은 Supabase가 준 `id`·`email`·`nickname`(`user_metadata.oreum_profile.nickname`)·
`providers`를 들고 있다. 이메일·닉네임은 없을 수 있다(소셜 회원).
회원별 데이터를 이 서버 DB에 저장할 일이 생기면 이 uuid를 키로 쓴다. 이 서버에는 회원 테이블이 없다.

## 권한

- 지금은 관리자 전용 API가 없어서 `Role`을 두지 않는다. 로그인한 회원은 모두 같은 권한이다
- `@EnableMethodSecurity`는 켜 둔다. 관리자 API가 생기면 오름잇의 `JEJU_ADMIN_USER_IDS`처럼
  관리자 uuid 목록을 환경변수로 받아 `UserPrincipal.getAuthorities()`에 `ROLE_ADMIN`을 붙이는 방식으로 더한다.
  권한을 토큰이나 클라이언트가 보낸 값에서 읽지 않는다
- 권한이 모자라면 `CustomAccessDeniedHandler`가 403 `AUTH_FORBIDDEN`으로 응답한다
