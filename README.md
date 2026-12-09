# yuramit-backend

유람잇(Yuramit, 옛 이름 Tour Navigator) API 서버(Spring Boot).
유람잇은 영상 속 장소를 따라 걷는 여행 계획 앱이다.
장소·코스 데이터와 로그인 회원 확인을 맡고, 추천 계산은 별도 `data-server`(FastAPI, 저장소 `yuramit-data`)가 맡는다.
회원 계정은 오름잇(oreumit) Supabase 계정을 쓴다. 이 서버는 계정을 만들거나 토큰을 발급하지 않는다.

## 저장소 이동 안내 (2026-12-02)

`TourLabOrganization/backend`를 `OREUM-IT/yuramit-backend`로 옮기면서 이름을 바꿨다.
옛 주소도 GitHub가 넘겨주지만 새 주소를 쓴다.

| 옛 주소 | 새 주소 |
|---|---|
| https://github.com/TourLabOrganization/backend | https://github.com/OREUM-IT/yuramit-backend |

이미 클론해 둔 곳은 원격 주소만 바꾼다.

```bash
git remote set-url origin https://github.com/OREUM-IT/yuramit-backend.git
```

- 배포 이미지는 `cd.yml`이 저장소 이름으로 만들므로 `ghcr.io/oreum-it/yuramit-backend`로 바뀐다.
  옛 이미지 `ghcr.io/tourlaborganization/backend`는 더 갱신되지 않는다
- 함께 옮긴 저장소: `frontend` → `yuramit-frontend`, `data-server` → `yuramit-data`,
  `adroid-app` → `yuramit-android`, `Data-Analytics` → `yuramit-analytics`.
  `Tour-Navigator-App`은 이름 그대로 `OREUM-IT`로 옮겼다
- 웹은 그 뒤(2026-12-03) `yuramit-frontend`에서 `yuramit-web`(비공개)으로 옮겼다.
  `yuramit-frontend`는 그 뒤에도 장소 데이터 PR 몇 개를 2026-12-04까지 받았고, 그 PR들은 2026-12-09에
  `yuramit-web`에 합쳐졌다. 이제 `yuramit-frontend`는 새 변경을 받지 않고,
  그 옛 배포(`https://tour-navigator.vercel.app`)만 당분간 돈다

## 코드 이름 변경 (2026-12-09)

옛 코드 이름 `tourlab`을 유람잇 이름으로 바꿨다.
API 경로 · 요청 · 응답 본문(`/v3/api-docs` 포함)과 동작은 그대로다. **로그는 바뀐다** (아래).

| 항목 | 옛 이름 | 새 이름 |
|---|---|---|
| Java 패키지 | `com.tourlab.api` | `com.oreumit.yuramit` |
| 메인 클래스 | `TourlabApiApplication` | `YuramitApiApplication` |
| Gradle `rootProject.name` (jar 이름) | `tourlab-api` | `yuramit-api` (`yuramit-api-0.0.1-SNAPSHOT.jar`) |
| Gradle `group` | `com.tourlab` | `com.oreumit` |
| `spring.application.name` | `tourlab-api` | `yuramit-api` |

- 로그에서 바뀌는 것: 기본 로그 줄의 앱 이름(`[tourlab-api]` → `[yuramit-api]`), 앱 클래스가 남기는 줄의
  로거 이름(`com.tourlab.api.…` → `com.oreumit.yuramit.…`. 줄에는 40자에 맞춰 줄인 꼴로 찍혀
  `c.t.a.…` · `c.t.api.…`가 `c.o.y.…`가 된다), 스택 트레이스의 클래스 이름, 예외 메시지에 든 클래스 이름
  (예: 본문 JSON이 DTO 모양이 아닐 때 남는 `[본문 파싱 실패] JSON parse error: Cannot deserialize value of type …`
  경고에 `com.oreumit.yuramit.domain.itinerary.dto.ItineraryRequest`가 찍힌다).
  응답 본문의 에러 메시지는 `ErrorCode`의 문구라 그대로다.
  기동 줄은 로거 칸이 `com.tourlab.api.TourlabApiApplication`에서 `c.oreumit.yuramit.YuramitApiApplication`으로,
  메시지가 `Starting TourlabApiApplication …`에서 `Starting YuramitApiApplication …`으로 바뀐다.
  로거 칸은 40자가 될 때까지 뒤에 공백을 채워 찍히므로(옛 줄은 4칸, 새 줄은 2칸 띄고 `:`가 온다)
  기동 줄은 로거 이름과 메시지를 따로 찾는다
- 옛 패키지 · 앱 이름에 건 로그 설정과 필터는 오류 없이 듣지 않게 된다. `develop` 머지가 곧 EC2 배포이므로
  머지 전에 EC2 `~/app/app.env`(예: `LOGGING_LEVEL_COM_TOURLAB_API…`)와 로그를 거르는 필터 · 알림에
  `com.tourlab` · `c.t.a.` · `c.t.api.` · `tourlab-api` · `TourlabApiApplication`이 있는지 보고 새 이름으로 바꾼다
- 바꾸지 않은 것: DB · 사용자 · 컨테이너 이름(`tourlab`, `tourlab-db`), EC2 서버, 환경 변수 이름, 테이블 이름.
  테이블 이름은 엔티티마다 `@Table(name = ...)`로 적혀 있어 패키지와 무관하다
- 바꾸기 전에 딴 브랜치를 rebase하거나 merge하면, 그 브랜치에서 새로 만든 파일은 어느 폴더에 만들었느냐에 따라 달라진다.
  이름을 바꾸기 전부터 있던 폴더(예: `domain/place/controller/`)에 만든 파일이면 git이
  `CONFLICT (file location): … suggesting it should perhaps be moved to src/main/java/com/oreumit/yuramit/….`를 내며
  멈추고, 파일은 이미 그 새 자리에 옮겨 둔다(`merge.directoryRenames`의 기본값 `conflict`. `true`로 둔 사람은
  멈추지 않고 옮기기만 한다). 옮겨진 파일의 첫 줄은 `package com.tourlab.api...` 그대로라서
  `git add`로 충돌을 풀면 옛 `package` 줄이 그대로 남고, 폴더만 봐서는 놓친다. 폴더와 패키지가 달라도 컴파일은 된다.
  새 폴더에 만든 파일이면(새 도메인, `docs/naming.md`대로 도메인에 처음 만드는 `service/` 등) git은 충돌을 내지도,
  파일을 옮기지도 않는다(`merge.directoryRenames`가 `true`여도 같다). 파일은 옛 `package` 줄과 함께
  `src/main/java/com/tourlab/api/…`에 남고, 다른 충돌이 없으면 rebase · merge가 그대로 끝난다.
  다른 파일 때문에 멈춰도 이 파일은 충돌 목록에 나오지 않는다.
  그래서 git이 멈췄든 멈추지 않았든 rebase · merge를 마친 뒤 아래 명령이 아무것도 내지 않아야 한다.

  ```bash
  git grep -n 'com\.tourlab' -- src
  ```

  옛 `package` 줄이 남은 클래스는 `@SpringBootApplication`이 찾는 `com.oreumit.yuramit` 밖이라 빈으로 등록되지 않고,
  그 안의 컨트롤러 · `@Component` · `@Configuration`이 배포에서 소리 없이 빠진다.
  나오면 `package` · `import`를 `com.oreumit.yuramit...`로 고치고 파일을 같은 이름의 폴더로 옮긴다.
  놓쳐도 테스트 `PackageLayoutTest`가 컴파일된 메인 · 테스트 클래스가 모두 `com.oreumit.yuramit` 아래인지
  검사하므로 `./gradlew build`(CI)가 실패한다
- 바꾸기 전에 빌드한 `build/libs/`에는 옛 jar가 남는다. 로컬에서 이미지를 만들기 전에 `clean`한다 (아래 「로컬에서 이미지 빌드」)

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 21 |
| 프레임워크 | Spring Boot 4.0.7 (Spring Framework 7) |
| 빌드 | Gradle 9.5.1 (wrapper) |
| 데이터베이스 | PostgreSQL 16 |
| API 문서 | springdoc-openapi 3.0.3 (Swagger UI) |
| 인증 | Spring Security 7 oauth2 resource server(opaque token) — 오름잇 Supabase Auth로 토큰 확인 |
| 코드 포맷 | Spotless + google-java-format 1.22.0 |
| 배포 | GitHub Actions → GHCR → EC2 (arm64) + nginx + certbot |

## 저장소 구성

모두 GitHub `OREUM-IT` 조직에 있다.

| 저장소 | 역할 |
|---|---|
| `yuramit-backend` (이 저장소) | 장소·코스 API, 로그인 회원 확인, 배포 |
| `yuramit-web` (비공개) | Next.js 웹앱 (Vercel). 지금은 이 서버를 서버 쪽에서만 부른다. 옛 `yuramit-frontend`는 동결 |
| `yuramit-data` | 데이터랩·TourAPI 파이프라인과 추천 (FastAPI). 사설 IP라 이 서버만 호출한다 |
| `Tour-Navigator-App` | 기획 프로토타입 · 데이터랩 ETL |

## 들어 있는 것

| 영역 | 내용 |
|---|---|
| 장소·분석 | data-server 중계 5종. 계산은 data-server에서 끝나고 여기서는 넘겨주기만 한다 |
| 도메인 | `places` · `courses` · `course_places` 엔티티 (`users` · `refresh_tokens`는 「사용 중지」, `docs/entity.md`) |
| 공통 응답 | `ApiResult` / `ErrorResult` / `SuccessCode` / `ErrorCode` |
| 예외 처리 | `ApiException` + `GlobalExceptionHandler` (12개 핸들러) |
| API 문서 | `SwaggerConfig` + `@ApiErrorCodeExample(s)` — 에러 코드 상수에서 응답 예시 생성 |
| 인증 | 오름잇 Supabase access token 확인(`GET /auth/v1/user`), 성공만 짧게 캐시 |
| 인가 | `@EnableMethodSecurity`, 401/503/403 JSON 응답 핸들러 |
| JPA | `BaseTimeEntity` + `JpaAuditingConfig` |
| 헬스체크 | `GET /health` |
| 툴링 | Spotless, `lombok.config`(위험한 lombok 애노테이션 컴파일 차단), pre-commit hook |
| 테스트 | Testcontainers(PostgreSQL 16) 기반 컨텍스트 로드 + 가짜 Supabase Auth 인증·data-server 중계 통합 테스트 + `PackageLayoutTest`(모든 클래스가 `com.oreumit.yuramit` 아래인지 검사. 스프링 컨텍스트도 Docker도 없이 돈다) |
| CI/CD | CI(포맷+빌드+테스트), CD(GHCR 이미지 → EC2 배포 → 헬스체크), Release(PR 제목 기반 태깅) |
| 컨벤션 | `CLAUDE.md` + `docs/` 9개 문서 (`AGENTS.md`는 `CLAUDE.md`를 가리키는 포인터) |

## 도메인 모델

```
Course ──< CoursePlace >── Place
```

- `Place` — 장소 그 자체. 이름·좌표·좌표 출처·지역·설명·운영시간·배지(유네스코/무장애/한국관광 100선).
- `Course` — 영상 한 편(또는 한 작품)을 따라 도는 코스.
- `CoursePlace` — 코스에 장소가 어떻게 들어가는지. 순번과 장면 설명은 코스마다 다르므로 여기에 둔다.
  `sequence`가 `null`이면 번호 없이 지도에만 찍히는 주변 장소다.

`Place.code`는 프로토타입이 쓰던 문자열 식별자(`'jd1'`)를 그대로 유지한 자연키다.
ETL을 다시 돌려도 같은 장소를 찾아내는 데 쓴다.

**이 엔티티들은 아직 API가 쓰지 않는다.** 장소는 data-server에서 그대로 넘겨주고 있다.
사용자가 일정을 저장하거나 장소를 찜하는 기능이 생기면 그때 채운다.

**아직 믿을 수 없는 값이 둘 있다.** 코드 주석에도 적어 뒀다.

- `Place.category` — 프로토타입의 `cat`을 옮긴 것이라 오분류가 있다.
  이름에 해수욕장·해변·해안이 들어간 91곳 중 41곳만 `SEA`이고 해운대해수욕장은 `NATURE`다.
  TourAPI 표준 분류로 다시 매기기 전까지 필터 기준으로 쓰지 않는다.
- `Place.dwellMinutes` — 전부 10분 단위이고 산출 근거가 기록돼 있지 않다.
  재산정 전까지 정렬·일정 계산의 근거로 삼지 않는다.

## API

전체 명세는 `/swagger-ui.html`.

### 장소·분석

data-server가 만든 결과를 넘겨준다. 로그인 없이 부를 수 있다.

| 메서드 | 경로 | 내용 |
|---|---|---|
| GET | `/api/v1/places` | 장소 정본의 active 장소 4,827곳. `?region=경주`로 거른다 |
| POST | `/api/v1/itinerary` | 코스나 장소 목록 → 일자별 도착·출발 시각 |
| GET | `/api/v1/tfi` | 지역×테마 강도(TFI) |
| GET | `/api/v1/staytime` | 지역 체류시간과 전국 대비 지수 |
| GET | `/api/v1/personas` | 사용자 유형과 군집 코드 |
| POST | `/api/v1/recommend` | 설문 응답 → 테마 추천 순위 |

**추천에는 `region`을 함께 보낸다.** 그래야 데이터랩 지역×테마 강도가 점수에 반영된다.
반영 여부는 응답의 `regionApplied`와 `sources`로 확인한다.

```
region 있음 → sources: ["국민여행조사", "외래관광객조사", "한국관광 데이터랩 (지역×테마 강도 TFI)"]
region 없음 → sources: ["국민여행조사", "외래관광객조사"]
```

`/api/v1/personas`의 테마 순위는 지역을 반영하지 않은 참고값이다. 실제 추천은 `/api/v1/recommend`로 받는다.

전체 장소 응답은 약 5MB다. 화면에서는 `?region=`으로 좁혀 쓴다.

장소 정본은 `yuramit-data`의 `places.json`(v2)이다. 장소 id는 바뀌지 않는다.
목록에는 active 장소만 나오고, 장소마다 v2 필드(`status`·`aliasOf`·`macro`·`pickCity`·`signgu`·
`nameZh`·`nameJa`·`contentId`)가 붙는다. 일정 API는 합친 옛 id를 남긴 id로 풀어 주고(`resolvedIds`),
풀린 id가 같은 장소는 처음 자리에만 넣는다(뒤에 다시 나온 값은 `duplicateIds`. 같은 id를 두 번 준 경우도 포함).
뺀 장소가 들어 있으면 410 `PLACE_REMOVED`와 `removedPlaces`(id·사유)를 돌려준다.
부른 쪽은 그 id만 빼고 다시 부른다 (`docs/error-code.md`).

data-server에 닿지 못하면 502 `DATA_SERVER_UNAVAILABLE`을 돌려준다.

### 장소 좌표의 데이터 출처 (Overture Maps)

`/api/v1/places`가 넘겨주는 장소 좌표에는 [Overture Maps](https://overturemaps.org) 데이터가 들어 있다.
`yuramit-data`가 장소 좌표를 고칠 때 Overture Maps places 테마(릴리스 2026-09-23.1)를 근거로 썼고,
지금 좌표가 그 고침인 active 장소가 1,192곳이다(Overture 장소 점 좌표를 그대로 쓴 693곳, 대조만 한 499곳).
옮긴 것은 좌표 값뿐이다(이름·주소·카테고리 없음).

- 표기: © Overture Maps Foundation
- 라이선스: places 테마는 [CDLA-Permissive-2.0](https://cdla.dev/permissive-2-0/),
  그중 Foursquare에서 온 레코드는 [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0)이다.
  어느 좌표가 Foursquare 레코드에서 왔는지 기록하지 않았으므로 둘 다 적용된다
- 표기 전문과 해당 범위는 `yuramit-data`의 [`NOTICE`](https://github.com/OREUM-IT/yuramit-data/blob/develop/NOTICE),
  라이선스 전문은 [`LICENSES/`](https://github.com/OREUM-IT/yuramit-data/tree/develop/LICENSES)에 있다
- 이 서버는 좌표를 저장하지 않고 data-server 응답을 넘기기만 한다.
  이 좌표를 화면에 보여 주거나 다시 배포하는 쪽은 위 표기를 함께 보여 준다
- data-server는 같은 표기와 라이선스를 `GET /v1/attribution`(라이선스 전문은
  `GET /v1/attribution/licenses/{spdx}`)으로 주는 경로를 더하고 있다
  (`yuramit-data` `claude/places-after-migration` 브랜치, 2026-12-03 기준 develop 머지 전).
  이 서버는 아직 그 경로를 중계하지 않는다

### 인증

유람잇 계정은 오름잇(oreumit) Supabase 계정이다. 웹·앱이 오름잇 Supabase로 로그인하고
받은 access token을 `Authorization: Bearer`로 보낸다. 이 서버는 그 토큰을 Supabase Auth에 물어 확인한다.

| 메서드 | 경로 | 인증 |
|---|---|---|
| GET | `/api/v1/users/me` | 오름잇 Supabase access token. 오름잇 계정(id·email·nickname·providers)을 준다 |
| GET | `/health` | 불필요 |

토큰이 잘못되면 401 `AUTH_TOKEN_INVALID`, Supabase에 닿지 못하면 503 `AUTH_SERVER_UNAVAILABLE`이다.

**자체 회원가입·로그인·카카오 로그인·재발급·로그아웃 API(`/api/v1/auth/*`)는 2026-12에 지웠다.**
옛 웹 배포(`OREUM-IT/yuramit-frontend`, `tour-navigator.vercel.app`)가 이 API로 로그인했으므로
배포 후 그쪽 로그인은 동작하지 않는다(받아들인 결정). 자세한 규약은 `docs/security.md`.

## 들어 있지 않은 것

**코스 API.** 어느 장소가 어느 코스에 몇 번째로 들어가는지는 data-server가 아직 내려주지
않는다(`/v1/places`에 순번과 코스 이름이 없다). 나오면 중계를 붙인다.

그 밖에 장소 시드 데이터, 찜·일정 저장, 마이그레이션 도구, 파일 업로드, APM 에이전트.
회원가입·소셜 로그인·비밀번호 재설정은 오름잇 Supabase가 맡으므로 이 서버에 두지 않는다.

스키마는 Hibernate `ddl-auto`가 만든다. 로컬은 `update`, 테스트는 `create-drop`이다.
운영에 올리기 전에 마이그레이션 도구를 붙이고 `validate`로 바꾼다 (`docs/entity.md`).

## 실행 방법

### 환경 설정

- JDK 21
- Docker (로컬 DB와 Testcontainers에 쓴다)

```bash
docker compose -f docker-compose.dev.yml up -d
cp .env.example .env
```

`.env.example`의 로컬 값은 위 컨테이너에 그대로 맞춰져 있다. 채워야 하는 건 셋이다.

| 이름 | 설명 |
|---|---|
| `DATA_SERVER_URL` | data-server 주소. 없으면 기동하지 않는다 |
| `SUPABASE_URL` | 오름잇 Supabase 프로젝트 주소(`https://<ref>.supabase.co`). 없으면 보호 API만 503 |
| `SUPABASE_PUBLISHABLE_KEY` | 오름잇 Supabase publishable 키. `sb_secret_` 키는 받지 않는다 |

**`.env`를 읽어 주는 라이브러리는 없다.** 파일만 만들어 두면 값이 들어가지 않으니 직접 내보낸다.

```bash
set -a && . ./.env && set +a
```

data-server는 사설 IP(`172.31.15.78`)라 밖에서 닿지 않는다. 로컬에서 붙이려면 터널을 판다.

```bash
ssh -i <키> -f -N -L 8000:172.31.15.78:8000 ec2-user@<API 서버>
# 그리고 DATA_SERVER_URL=http://localhost:8000
```

### 실행

```bash
./gradlew installGitHooks   # 최초 1회
./gradlew bootRun
```

`installGitHooks`는 `core.hooksPath`를 `.githooks`로 바꿔 커밋할 때 `spotlessCheck`가 돌게 한다.

### 확인

- 헬스체크: `GET http://localhost:8080/health`
- API 문서: http://localhost:8080/swagger-ui.html

### 테스트

```bash
./gradlew test
```

### 커밋 전

```bash
./gradlew spotlessApply
```

pre-commit hook은 `spotlessCheck`로 검사만 하고 자동 수정은 하지 않는다.

> **주석은 `//`로 쓴다.** google-java-format 1.22.0이 Javadoc(`/** */`)을 재정렬할 때
> `NoSuchMethodError`로 죽어서 포맷 검사가 막힌다. 설명이 길면 `//` 여러 줄로 쓴다.

JDK가 여러 개 깔려 있으면 spotless가 21이 아닌 JDK를 잡아 같은 오류가 난다.

```bash
JAVA_HOME=/path/to/jdk-21 ./gradlew spotlessApply
```

## 배포

브랜치는 `develop`(개발·배포)과 `main`(릴리스) 2개를 쓴다 (`docs/git.md`).
기본 브랜치는 `develop`이다.

`cd.yml`은 `develop` 푸시마다 이미지를 GHCR에 올리고 EC2에서 `docker compose`로 띄운 뒤
`https://$DOMAIN/health`로 헬스체크한다.

| 종류 | 이름 | 용도 |
|---|---|---|
| Secret | `EC2_HOST` `EC2_USER` `EC2_SSH_KEY` | 배포 대상 접속 |
| Variable | `SERVICE_URL` | Environment 배포 링크 |

서버 준비(인스턴스·DB·보안 그룹·인증서)는 `docs/infra.md`에 있다.
배포 대상이 x86이면 `cd.yml`의 `platforms`를 `linux/amd64`로 바꾼다.

`release.yml`은 `main`으로 머지된 PR 중 제목이 `release: ... vX.Y.Z`인 것에 대해
GitHub Release를 만든다.

### 로컬에서 이미지 빌드

`Dockerfile`은 `build/libs/*-SNAPSHOT.jar`에 맞는 jar 하나를 `app.jar`로 복사한다(`-plain.jar`는 맞지 않는다).
jar 이름은 `settings.gradle`의 `rootProject.name`을 따른다(`yuramit-api-0.0.1-SNAPSHOT.jar`).
이름을 바꾸기 전에 빌드한 `build/libs/`에는 옛 `tourlab-api-0.0.1-SNAPSHOT.jar`가 남아 있어,
그대로 빌드하면 SNAPSHOT jar가 두 개 맞고 `COPY`가 실패한다. 로컬에서는 먼저 `clean`한다.

```bash
./gradlew clean bootJar
docker build -t yuramit-backend .
```

CD는 매번 `./gradlew clean build`로 새로 빌드하므로 해당하지 않는다.
