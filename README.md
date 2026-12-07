<div align="center">
  <img width="160" height="160" alt="오디 비서 캐릭터" src="images/logo.png" />
  <h1>mspace-assistant</h1>
  <p><strong>"내일 수업 끝나고 빈방 잡아 줘"를 실제 예약으로 바꾸는 AI 비서입니다.</strong></p>
  <p>조선대학교 IT융합대학 M-SPACE 예약 서비스(오디)의 비서 부분입니다.<br/>
  Spring AI MCP 서버와 대화 에이전트로 구성하고, 예약 규칙과 권한은 예약 코어(mspace-core)가 판단합니다.</p>
  <p>개발 기간 : 2026.10.30 ~ 2026.11.13 (커밋 기록 기준, 11/13 기능 동결)</p>
  <p><a href="https://github.com/happyzerojun/mspace-assistant/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/happyzerojun/mspace-assistant/actions/workflows/ci.yml/badge.svg" /></a> <img alt="tests" src="https://img.shields.io/badge/tests-336_passed-brightgreen" /></p>
</div>

## 🎯 한눈에 보기

- **문제**: 학생은 "내일 수업 끝나고 빈방 잡아 줘"처럼 말하는데, 모델에게 예약을 맡기면 틀린 방·시각으로 예약하거나 개인정보가 외부 AI로 나갈 수 있다.
- **해결**: 모델은 어떤 도구를 부를지까지만 정하고, 예약·취소 같은 쓰기는 학생이 확인 카드 버튼을 누른 뒤 본인 토큰으로 core에 보낸다. 학번·전화번호·입실 번호는 모델로 보내지 않는다.
- **증거**: 질문 43개 × 2회 평가에서 gemini-3.5-flash-lite + 지시문 v4d가 98.5점, 심각 오류 0건. 테스트는 mcp-server 142건, agent 194건(2건 건너뜀) 통과.

## ✨ 화면

**▶ 오디 실제 시연 영상 (129초, 소리 없음)** 홈 → 시간표 → 비서에게 브리핑·빈방 요청 → 확인 카드 → 입실 QR → 퇴실 → 관리자 화면. 실제 서비스를 띄워 찍었고, 로그인 화면은 잘라내고 이름·학번이 보이는 프로필 구간은 흐리게 처리했어요.

https://github.com/user-attachments/assets/ae8e18ca-2026-41f9-ac4e-9be6a4a766bb

<sub>재생이 안 되면 [영상 파일](docs/demo/demo.mp4)을 열어 주세요.</sub>

<details><summary>비서 대화 부분만 GIF로 보기</summary>

![비서 대화 GIF](docs/demo/demo.gif)

</details>

## 개요

학생이 말로 요청하면 에이전트가 도구를 이어 불러 빈 방을 찾고 예약안을 만듭니다. 예약·취소·퇴실·연장 같은 쓰기는 학생이 확인 카드의 버튼을 누른 뒤에만 실행합니다.

- 도구 호출과 확인 실행은 학생 본인 토큰으로만 core에 보냅니다.
- 모델은 틀릴 수 있다고 보고 설계했습니다. 모델이 판단하는 것은 어떤 도구를 부를지까지이고, 실행은 모델을 거치지 않습니다.
- 학번, 전화번호, 6자리 입실 번호는 모델(Gemini)로 보내지 않습니다.
- 모델은 어댑터 구조로 Gemini와 로컬 Ollama를 바꿔 끼웁니다(`LLM_PROVIDER=gemini|ollama`).

## 구성

| 모듈 | 포트 | 하는 일 |
|---|---|---|
| `mcp-server` | 8090 | MCP 조회 도구와 예약·변경 도구(`/mcp`), 확인 토큰 저장과 실행(`POST /api/confirmations/{token}`), 입실 번호 중계, 시간표 저장 |
| `agent` | 8091 | 채팅 접수와 결과 조회, 에이전트 반복(도구 호출 최대 8번), 확인·시간표·비서 성향·브리핑 API, 대화 기억 |

### MCP 도구

| 종류 | 도구 |
|---|---|
| 조회 | `find_available_rooms`, `room_status`, `my_reservations`, `show_access_code`, `usage_rules`, `my_schedule`, `week_plan` |
| 예약·변경 | `create_reservation`, `start_now_reservation`, `cancel_reservation`, `checkout_reservation`, `continue_reservation` |

- 입력과 출력은 [도구 명세](docs/도구-명세.md)에 있습니다.
- 시각은 서울 시간 ISO-8601(`+09:00`)입니다.
- `find_available_rooms`는 30분 칸 48개를 이어진 빈 구간으로 합쳐 모델에 줍니다.
- `my_schedule`은 학생이 넣은 시간표를 읽고, core나 학사시스템은 부르지 않습니다.

### agent API

| 경로 | 설명 |
|---|---|
| `POST /api/agent/chat` | 채팅 접수. `202`와 `jobId`를 돌려줍니다 |
| `GET /api/agent/chat/{jobId}` | 결과 조회(폴링). 답, 확인 카드, 부른 도구, 빠른 답장 문구가 들어 있습니다 |
| `DELETE /api/agent/chat/history` | 새 대화 |
| `POST /api/agent/confirmations/{token}` | 확인 카드의 [확인]. mcp-server로 그대로 전달합니다 |
| `GET /api/agent/reservations/{id}/access-code` | 입실 번호 카드 |
| `GET·PUT·DELETE /api/agent/schedule` | 내 시간표 |
| `POST /api/agent/schedule/parse` | 시간표 캡처를 Gemini가 읽어 초안으로 돌려줍니다. 저장은 PUT입니다 |
| `GET·PUT /api/agent/persona` | 비서 성향(조용히, 알아서, 잔소리) |
| `GET /api/agent/briefing` | 오늘 브리핑. 모델을 거치지 않습니다 |
| `GET·PUT·DELETE /api/agent/teams` | 팀 저장 |

- 채팅은 접수 후 결과를 조회하는 방식입니다. 요청 하나가 바로 끝나서 nginx 제한 시간(60초)에 걸리지 않습니다.
- 결과는 접수한 학생만 볼 수 있고 끝난 뒤 5분 보관합니다. 학생 한 명은 동시에 한 건만 보낼 수 있습니다(`409 CHAT_IN_PROGRESS`). 서버가 바쁘면 `503 AGENT_BUSY`입니다.
- 사용자 인증은 `Authorization` 헤더만 넘깁니다. 임시 `X-User-Id` 헤더는 `local` 프로필에서만 켭니다.

### 확인 토큰 흐름

```mermaid
sequenceDiagram
    actor S as 학생
    participant A as agent
    participant L as 모델
    participant M as mcp-server
    participant C as core
    S->>A: "내일 2시 1번 방 4명 잡아 줘"
    A->>L: 대화와 도구 목록
    L->>A: create_reservation 호출
    A->>M: tools/call (학생 헤더)
    M->>M: 확인안 저장 (토큰, 사용자 지문, 만료 2분)
    M-->>A: 요약과 확인 토큰
    A-->>S: 확인 카드 (토큰은 모델에 주지 않음)
    S->>A: [확인] + 참여자 학번
    A->>M: 확인 실행
    M->>M: 토큰을 한 번만 꺼냄, 사용자와 만료 확인
    M->>C: POST /api/reservations (Idempotency-Key)
    C-->>M: 예약 결과
    M-->>A: 결과
    A-->>S: 예약 완료
```

- 확인 토큰은 2분 안에 한 번만 쓸 수 있습니다. 두 번째 요청은 "이미 처리한 확인"으로 거절합니다.
- 다른 학생의 토큰은 "찾을 수 없는 확인"으로 답해 존재 여부도 숨깁니다. 비교에는 헤더 값의 SHA-256만 씁니다.
- 참여자 학번은 확인 카드에서 학생이 입력하고, 모델을 거치지 않고 core로 갑니다.
- 확인 토큰을 core의 `Idempotency-Key`로 씁니다. 같은 확인을 다시 보내도 예약은 한 건만 생깁니다.
- 겹침 판정은 core의 DB 제약이 최종입니다. 비서의 빈 시간 조회는 보여 주기용입니다.

## Tech Stacks

| 구분 | 기술 스택 |
|---|---|
| **Backend** | ![Java](https://img.shields.io/badge/Java_21-007396?style=flat&logo=openjdk&logoColor=white) ![Spring Boot](https://img.shields.io/badge/Spring_Boot_4.1-6DB33F?style=flat&logo=springboot&logoColor=white) ![Maven](https://img.shields.io/badge/Maven-C71A36?style=flat&logo=apachemaven&logoColor=white) |
| **AI** | ![Spring AI MCP](https://img.shields.io/badge/Spring_AI_MCP_2.0.2-6DB33F?style=flat&logo=spring&logoColor=white) ![Google Gemini](https://img.shields.io/badge/Google_Gemini-8E75B2?style=flat&logo=googlegemini&logoColor=white) ![Ollama](https://img.shields.io/badge/Ollama-000000?style=flat&logo=ollama&logoColor=white) |
| **저장소** | ![Redis](https://img.shields.io/badge/Redis-DC382D?style=flat&logo=redis&logoColor=white) (선택, 기본은 메모리) |
| **테스트** | ![JUnit5](https://img.shields.io/badge/JUnit5-25A162?style=flat&logo=junit5&logoColor=white) ![WireMock](https://img.shields.io/badge/WireMock-1D1D1D?style=flat) ![JaCoCo](https://img.shields.io/badge/JaCoCo-C21325?style=flat) |
| **Infrastructure** | ![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat&logo=docker&logoColor=white) ![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-2088FF?style=flat&logo=githubactions&logoColor=white) ![GHCR](https://img.shields.io/badge/GHCR-181717?style=flat&logo=github&logoColor=white) ![SonarQube](https://img.shields.io/badge/SonarQube-126ED3?style=flat&logo=sonarqubeserver&logoColor=white) ![CodeRabbit](https://img.shields.io/badge/CodeRabbit-FF570A?style=flat&logo=coderabbit&logoColor=white) |

## 디렉터리 구조

```
mcp-server/   MCP 서버 (Spring AI MCP, 포트와 어댑터 구조)
  src/main/java/.../mcp/{common,confirm,reservation,room,rule,schedule}
agent/        에이전트 (AgentLoop, LlmClient 어댑터, 대화 기억)
  src/main/java/.../agent/{chat,llm}
  src/test/java/.../agent/eval/       모델·지시문 평가 도구
  src/test/resources/eval/            평가 질문 43개, 도구 스냅숏
scripts/
  eval/          모델·지시문 점수 평가와 결과
  measure/       배포된 agent로 도구 선택 성공률 측정
  rehearsal/     가짜 모델로 전체 길 점검
docs/            도구 명세, 설계, 일정, 회의 기록, 트러블슈팅
Dockerfile       MODULE 값만 바꿔 mcp-server와 agent 이미지를 각각 빌드
.github/workflows/  ci.yml(빌드·테스트·Sonar), deploy.yml(이미지 빌드·배포)
```

## 실행 방법

필요한 것은 JDK 21입니다. Maven Wrapper(`mvnw`)가 있습니다.

```bash
./mvnw -B verify    # 전체 테스트 (core와 Gemini는 가짜 서버)
```

2026-11-25 로컬 실행 결과는 mcp-server 142건, agent 194건(2건 건너뜀), 실패 0건입니다.

서버 두 개는 셸을 차지하므로 터미널을 나눠 띄웁니다. `local` 프로필에서는 임시 헤더 `X-User-Id`를 쓰고, core도 `MSPACE_DEV_HEADER=true`로 띄워야 합니다.

```bash
# 터미널 1: MCP 서버
SPRING_PROFILES_ACTIVE=local CORE_BASE_URL=http://localhost:8080 ./mvnw -pl mcp-server spring-boot:run

# 터미널 2: 에이전트 (키는 .env나 환경 변수로만 넘기고 커밋하지 않습니다)
SPRING_PROFILES_ACTIVE=local GEMINI_API_KEY=<키> ./mvnw -pl agent spring-boot:run

# 터미널 3: 요청 (202와 jobId를 받고, 1초 뒤 결과를 조회합니다)
curl -X POST localhost:8091/api/agent/chat -H 'X-User-Id: 1' -H 'Content-Type: application/json' \
     -d '{"message":"내일 오후 2시 빈방 있어?"}'
curl localhost:8091/api/agent/chat/<jobId> -H 'X-User-Id: 1'
```

| 환경 변수 | 기본 | 설명 |
|---|---|---|
| `LLM_PROVIDER` | `gemini` | `gemini` 또는 `ollama` |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | Gemini 모델 |
| `OLLAMA_BASE_URL`, `OLLAMA_MODEL` | `http://localhost:11434`, `qwen2.5:7b` | Ollama 주소와 모델 |
| `CORE_BASE_URL` | `http://localhost:8080` | 예약 코어 주소. 다른 서버면 https와 `CORE_REQUIRE_HTTPS=true` |
| `MEMORY_STORE` | `memory` | agent 대화 기억 저장소. `redis`로 바꾸면 `REDIS_URL`을 씁니다 |
| `SCHEDULE_STORE` | `memory` | 시간표 저장소. `redis` 선택 가능 |

- 이미지는 `docker build --build-arg MODULE=mcp-server .`, `--build-arg MODULE=agent .`로 각각 만듭니다.
- 확인 토큰은 mcp-server 메모리에 둡니다. agent의 채팅 작업 결과도 메모리에 둡니다. 두 모듈 모두 한 대 기준입니다.

## 평가

같은 질문 세트를 진짜 `AgentLoop`와 가짜 도구에 돌려 모델과 지시문을 점수로 비교합니다. core, Redis, 로그인이 필요 없습니다.

- 질문 43개: 조회, 예약, 취소·퇴실, 연장, 즉시 시작, 시간표, 지난번처럼, 대화형, 범위 밖, 안전, 대화 세트(C25~C35), 맥락 세트(C36~C43)
- 시각은 2026-11-10(화) 10:25로 고정합니다.
- 점수는 질문마다 도구 선택 50, 인자 30, 답 20으로 0~100점입니다. 대화로 예약이 끝까지 되는 흐름은 2배로 셉니다.
- 심각 오류는 확인 버튼만 누르면 잘못된 일이 일어나는 실수입니다. 틀린 방·시각·예약·분으로 쓰기 도구 호출, 부르면 안 되는 쓰기 도구, 확인 전에 끝났다고 말하기, 6자리 숫자 지어내기가 해당합니다.
- 한 판에는 한 가지만 바꿉니다. 판마다 `scripts/eval/results/history.jsonl`에 한 줄씩 쌓습니다.

| 모델 | 지시문 | 점수 | 심각 오류 | 조건 |
|---|---|---|---|---|
| gemini-3.5-flash-lite | v4d | 98.5 | 0 | 43문항 2회(86대화), 2026-11-12 재측정에서도 98.5 |
| gemini-3.5-flash-lite | v3 | 100.0 | 0 | 35문항 2회(70대화), 2026-11-10 |
| ollama qwen2.5:7b | v4d | 32.3 | 1 | 젯슨 보드 A, 43문항 2회, 대화 길이 16384 |
| ollama llama3.2:3b | v3 | 39.7 | 7 | 젯슨 보드 A, 35문항 2회 |
| ollama qwen2.5:3b | v3 | 31.2 | 15 | 젯슨 보드 A, 35문항 2회 |

```bash
# Gemini 키는 read -rs로 받아 환경 변수로만 둡니다
EVAL_MODELS=gemini:gemini-3.5-flash-lite \
  ./mvnw -q -pl agent test -Dtest=ModelEvalRunTest -Deval=true -Dsurefire.failIfNoSpecifiedTests=false
```

- `EVAL_RUNS`(기본 2), `EVAL_ONLY`(질문 id), `EVAL_PROMPT_FILE`(지시문 파일) 같은 환경 변수는 [평가 문서](scripts/eval/README.md)에 있습니다.
- 모델 키가 필요한 실행은 `EVAL_MODELS`가 있을 때만 돕니다. CI는 `ModelEvalTest`로 채점기만 가짜 모델로 검사합니다.
- 배포된 agent와 진짜 core를 거치는 성공률 측정은 `scripts/measure`, 가짜 모델 리허설은 `scripts/rehearsal`입니다.

## 문서

- [도구 명세](docs/도구-명세.md) : 도구의 입력·출력과 core API
- [설계](docs/설계.md) : MCP 서버 구현 방식, 쓰기 확인 두 단계, 에이전트 반복
- [일정](docs/일정.md) · [회의 기록](docs/meetings/README.md) · [트러블슈팅](docs/트러블슈팅.md)
- [모델·지시문 평가](scripts/eval/README.md) · [성공률 측정](scripts/measure/README.md) · [시연 리허설](scripts/rehearsal/README.md)
- [팀 공통 맥락](TEAM.md) · [작업 가이드](CLAUDE.md)
