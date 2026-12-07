# capacity-reservation

시간대 용량 예약에서 **동시에 들어온 요청끼리 용량 규칙을 지키는 방법**을 비교하고, 실제 PostgreSQL 위에서 테스트로 증명하는 프로젝트입니다.

> 규칙: 자원마다 용량이 있고, **어느 순간이든 겹치는 예약의 합 ≤ 용량**이어야 한다.
> 예약 하나가 여러 자원(회의실 + 프로젝터)을 함께 잡을 수 있다.

## 왜 어려운가 — Write Skew

예약은 "겹치는 예약의 합을 확인 → 새 행 INSERT" 순서로 처리합니다. 두 요청이 동시에 확인하면 둘 다 아직 서로의 INSERT를 못 본 상태라 둘 다 통과합니다.

```mermaid
sequenceDiagram
    participant T1 as 요청 1 (5개)
    participant DB as PostgreSQL (용량 10, 이미 5)
    participant T2 as 요청 2 (5개)
    T1->>DB: 겹치는 합 조회 → 5
    T2->>DB: 겹치는 합 조회 → 5
    T1->>DB: 5 + 5 ≤ 10 → INSERT, COMMIT
    T2->>DB: 5 + 5 ≤ 10 → INSERT, COMMIT
    Note over DB: 합계 15 > 용량 10 (초과 예약)
```

- 이미 있는 행을 잠가도 **아직 없는 행(동시에 들어올 INSERT)** 은 잠글 수 없습니다.
- PostgreSQL에는 MySQL 같은 갭 락이 없어서 범위 잠금으로도 막을 수 없습니다.
- 행 하나의 버전을 비교하는 낙관적 락도 "여러 행의 합" 규칙은 지키지 못합니다.

## 네 가지 전략

요청마다 `?strategy=` 로 골라 같은 조건에서 비교할 수 있습니다.

| 전략 | 방법 | 결과 |
|---|---|---|
| `NONE` | 잠그지 않음 | **초과 예약 발생** (비교용) |
| `SORTED` (기본) | 자원 행을 **id 순서로 한 번에** `FOR UPDATE` 한 뒤 확인 · 저장 | 정확히 용량만큼만 받음, 데드락 없음 |
| `UNSORTED` | 요청에 적힌 순서대로 하나씩 잠금 | `[A,B]`와 `[B,A]` 요청이 만나면 **데드락** (비교용) |
| `SERIALIZABLE` | 잠그지 않고 격리 수준을 SERIALIZABLE로 | DB가 충돌한 쪽을 직렬화 실패로 되돌림 → 재시도로 정확해짐 |

`SORTED`는 잠글 대상이 없어서 생기는 문제를, **잠글 수 있는 행(자원 행)을 먼저 잠그는 것**으로 해결합니다. 『데이터 중심 애플리케이션 설계』에서 말하는 **충돌 구체화(materializing conflicts)** 입니다. 모든 요청이 같은 순서로 잠그므로 순환 대기가 생기지 않습니다.

```sql
SELECT id FROM resource WHERE id IN (:ids) ORDER BY id FOR UPDATE
```

## 테스트가 증명하는 것

모든 테스트는 Testcontainers로 띄운 **실제 PostgreSQL 17**에서 돕니다. 경쟁이 매번 재현되도록, 테스트에서만 "확인과 쓰기 사이", "잠금과 잠금 사이"에 인위적 지연을 넣습니다(`reservation.demo.*`, 운영 기본값 0).

| 테스트 | 시나리오 | 검증 |
|---|---|---|
| `WriteSkewScenarioTest` | 용량 10에 5짜리 예약 10건 동시 | `NONE`: 3건 이상 성공 · 최대 사용량 > 10<br>`SORTED`: 정확히 2건 성공, 나머지 8건은 용량 초과로 거절<br>`SERIALIZABLE`: 정확히 2건, 직렬화 실패 후 재시도 발생 |
| `DeadlockScenarioTest` | `[A,B]`와 `[B,A]` 동시, 재시도 끔 | `UNSORTED`: 하나는 데드락(SQLSTATE 40P01)으로 실패<br>`SORTED`: 둘 다 성공 |
| `DeadlockRetryTest` | 같은 상황, 재시도 3회 | `UNSORTED`도 재시도로 둘 다 성공하지만 데드락 비용을 냄 → 예방이 먼저 |
| `CapacityTimelineTest` | 최대 동시 사용량 계산 | 서로 겹치지 않는 예약은 더하지 않음(스윕 라인) |
| `ReservationApiTest` | HTTP API | 201 · 409(용량 초과) · 취소 후 용량 반환 · 400 · 404 |

## 설계 메모

- **재시도는 트랜잭션 바깥에서.** 데드락 · 직렬화 실패로 되돌려진 트랜잭션은 이미 끝났으므로, 시도마다 `TransactionTemplate`으로 새 트랜잭션을 엽니다. 지수 백오프 + 지터로 같이 실패한 요청이 같은 순간에 다시 부딪히지 않게 합니다.
- **재시도 판정은 SQLSTATE로.** Hibernate · Spring이 감싼 예외 종류는 버전마다 달라질 수 있어, 원인 사슬에서 JDBC `SQLException`을 찾아 `40P01`(데드락) · `40001`(직렬화 실패) · `55P03`(잠금 불가)만 재시도합니다.
- **최대 동시 사용량은 스윕 라인으로.** 겹치는 예약을 모두 더하면 서로 겹치지 않는 예약(9–10시, 10–11시)까지 더해져 실제보다 붐빈다고 판단합니다. 시작에 +, 끝에 −를 찍고 시간순으로 훑어 실제 최댓값을 구합니다.
- **취소는 잠그지 않습니다.** 용량을 늘리는 방향이라 동시에 일어나도 규칙이 깨지지 않습니다.
- 전략별 결과와 재시도 원인은 Micrometer 카운터로 셉니다(`/actuator/metrics/reservation.requests`, `reservation.transient.failures`).

## 상세 화면 — 장애가 페이지 전체로 번지지 않게

`GET /api/resources/{id}/detail` 은 상품 상세 페이지처럼 여러 출처의 데이터를 한 화면에 모읍니다. 어느 한 곳이 느려지거나 죽어도 **그 칸만 비우고 나머지는 응답**합니다.

```mermaid
flowchart LR
    API["GET /detail"] -->|필수| DB[(자원 기본 정보)]
    API -->|동시에| U["사용 현황<br/>Redis 캐시 30초"]
    API -->|동시에| R["평점 서비스<br/>타임아웃 · 서킷 브레이커"]
    API -->|동시에| P["가격 서비스<br/>타임아웃 · 서킷 브레이커"]
    R -. 실패 .-> RL["마지막 정상값(STALE)"]
    P -. 실패 .-> PX["칸 비움(UNAVAILABLE)"]
```

| 칸 | 정상 | 실패하면 | 이유 |
|---|---|---|---|
| 기본 정보(DB) | 필수 | 404 | 이게 없으면 페이지 자체가 없다 |
| 사용 현황 | Redis 캐시(30초) | Redis 장애 → DB로 우회, DB 장애 → 칸 비움 | 읽기가 많아 캐시. **예약 판정은 캐시를 보지 않고 늘 DB + 락** |
| 평점(외부) | 타임아웃 300ms + 서킷 브레이커 | 마지막 정상값을 `STALE`로 | 조금 옛 평점은 보여 줘도 괜찮다 |
| 가격(외부) | 타임아웃 300ms + 서킷 브레이커 | 칸 비움(`UNAVAILABLE`) | **옛 가격은 잘못된 결제로 이어질 수 있어 보여 주지 않는다** |

- **타임아웃**: 상대가 느려지면 우리 스레드 · 연결이 묶여 같이 느려집니다. 기다림을 잘라 장애가 넘어오지 않게 합니다.
- **서킷 브레이커**(Resilience4j): 최근 호출의 실패율이 기준을 넘으면 서킷을 열어 **아예 부르지 않고 바로 대체값**을 냅니다. 일정 시간 뒤 몇 번만 시험해 회복을 확인합니다. 4xx(없는 자원)는 상대 고장이 아니라서 실패율에 넣지 않습니다.
- **페이지 시간 예산**(800ms): 세 칸을 가상 스레드로 동시에 부르고, 예산이 지나면 늦은 칸을 비우고 응답합니다.
- **캐시 무효화는 커밋 뒤 삭제**: 예약 · 취소가 커밋된 뒤 이벤트로 그 날짜 캐시를 지웁니다. 커밋 전에 지우면 그 틈에 옛 값이 다시 들어갈 수 있고, 값을 고쳐 넣으면 동시 갱신 순서에 따라 옛 값이 남을 수 있어서입니다. 남는 틈은 TTL이 막습니다.
- **캐시 장애 격리**: Redis 오류는 `LoggingCacheErrorHandler`로 기록만 하고 DB로 우회합니다. Redis 타임아웃도 200ms로 짧게 둡니다.

| 테스트 | 검증 (Docker 없이, 테스트 안에서 진짜 HTTP 서버로 장애를 흉내 냄) |
|---|---|
| `GuardedClientTest` | 3초 걸리는 응답을 300ms에 끊고 마지막 정상값을 STALE로 · 실패가 쌓이면 서킷이 열려 **서버 호출 0회** · 대기 뒤 시험 1번 성공하면 닫힘 · 404는 실패로 세지 않음 |
| `ResourceDetailServiceTest` | 평점이 죽어도 나머지 칸 응답 · 의존이 멈춰도 **페이지 예산 안에 응답** · 사용 현황 실패해도 페이지 유지 |
| `UsageCacheEvictorTest` | 예약이 걸친 날짜 · 자원의 캐시만 지움(자정 경계 포함) |
| `UsageCacheIntegrationTest` | 실제 PostgreSQL + Redis: 첫 조회가 Redis에 들어가고, 예약 커밋 뒤 지워져 새 값이 보임 |

```bash
# 가짜 외부 서비스에 장애 주입(로컬 시연용 /fake/**)
curl -X PUT localhost:8080/fake/chaos/rating -H 'Content-Type: application/json' -d '{"delayMs":2000,"failureRate":0}'
curl -s localhost:8080/api/resources/1/detail          # rating 칸만 STALE/UNAVAILABLE, 나머지는 정상
curl -s localhost:8080/api/ops/circuit-breakers         # {"rating":"OPEN", ...}
```

## 실행

필요한 것: Java 21, Docker

```bash
./gradlew test      # Testcontainers가 PostgreSQL · Redis를 띄워 전체 테스트
./gradlew bootRun   # compose.yaml의 PostgreSQL · Redis를 자동으로 띄우고 8080 포트로 실행
```

```bash
# 자원 만들기
curl -s localhost:8080/api/resources -H 'Content-Type: application/json' \
  -d '{"name":"회의실 A","capacity":10}'

# 예약 (strategy 생략 시 SORTED)
curl -s 'localhost:8080/api/reservations?strategy=SORTED' -H 'Content-Type: application/json' \
  -d '{"startAt":"2030-01-01T09:00:00Z","endAt":"2030-01-01T10:00:00Z","items":[{"resourceId":1,"units":5}]}'

# 기간 안 최대 사용량
curl -s 'localhost:8080/api/resources/1/usage?from=2030-01-01T09:00:00Z&to=2030-01-01T10:00:00Z'

# 취소
curl -s -X DELETE localhost:8080/api/reservations/1
```

오류는 RFC 9457 Problem Details로 돌려줍니다. 클라이언트는 `code`(`CAPACITY_EXCEEDED`, `LOCK_CONFLICT`, `NOT_FOUND`, `BAD_REQUEST`)로 분기합니다.

## 기술

Java 21 · Spring Boot 4.2 · Spring Data JPA (Hibernate 7) · PostgreSQL 17 · Redis 7 · Resilience4j · Flyway · Testcontainers · Micrometer

## 다음 단계

- [x] 1단계 — 잠금 전략 비교와 동시성 테스트
- [x] 2단계 — 상세 화면 장애 격리: Redis 캐시 · 타임아웃 · 서킷 브레이커 · 페이지 시간 예산
- [ ] 3단계 — 예약 확정을 외부 시스템 승인으로: Outbox로 이벤트 발행, Kafka 결과 소비(멱등), 결과를 놓쳐도 스윕으로 대조
- [ ] 4단계 — k6 부하 테스트: 전략별 처리량 · 지연(p95) · 실패율, 상세 화면 캐시 적중 · 의존 장애 시 지연 비교
