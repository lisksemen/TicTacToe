# Distributed Tic-Tac-Toe

Two Spring Boot services play tic-tac-toe against themselves while a browser watches the board fill
in live. The game logic itself is a few lines; the parts worth reviewing are the service boundary,
the failure handling, and the tests. Those are what the notes below cover.

```
 Browser (UI :8080)
    │   POST /sessions  ·  open SSE  ·  POST /simulate
    ▼
 Game Session :8081  ──REST (WebClient + Resilience4j)──▶  Game Engine :8082
    │                                                       in-memory board + rules
    └── SSE: SUBSCRIBED · SESSION_STARTED · MOVE_MADE × n · GAME_OVER ──▶ Browser

 in-memory session history (the board is replayed from it)
```

- **Game Engine** (`:8082`) — the referee. Owns the board and the rules: validate a move, apply it,
  report in-progress / win / draw. Knows nothing about sessions or players.
- **Game Session** (`:8081`) — the host. Creates sessions, generates moves for both players, forwards
  them to Engine, and streams updates to the UI over SSE.

## Run

Prerequisites: Docker with Compose, or a JDK 17 for the bare-metal path (the Gradle toolchain is
pinned to 17).

```bash
docker compose up --build
```

Open <http://localhost:8080> and click **Start Simulation** to watch a game play out. Swagger UI is
per service: Engine <http://localhost:8082/swagger-ui.html>, Session
<http://localhost:8081/swagger-ui.html>.

Without Docker:

```bash
./gradlew :game-engine:bootRun     # terminal 1  →  :8082
./gradlew :game-session:bootRun    # terminal 2  →  :8081 (needs Engine up; ENGINE_BASE_URL defaults to http://localhost:8082)
```

`SIMULATION_STEP_DELAY_MS` (default 500 ms) paces the moves so the board is watchable.

## Tests

```bash
./gradlew test     # 46 tests across 9 classes
```

The suite is layered on purpose:

- **Domain** (`GameTest`) — all 8 winning lines via `@ParameterizedTest`, a draw, and every rejection
  (wrong turn, occupied cell, out of bounds, move after finish).
- **Concurrency** (`GameServiceConcurrencyTest`) — 50 threads race the same cell; exactly one wins,
  the other 49 fail deterministically.
- **Controller slices** (`GameControllerTest`, `SessionControllerTest`) — `@WebMvcTest`, asserting
  `application/problem+json` and the 201 / 202 / 404 contract.
- **Engine client** (`EngineClientWireMockTest`) — error-code mapping over WireMock: 4xx → typed
  `EngineClientException`, 5xx → retryable `EngineUnavailableException`.
- **Simulation loop** (`MatchSimulatorTest`) — turn progression and every terminal outcome (X / O /
  draw), clean stop on `GAME_FINISHED`, fatal handling of an unexpected 4xx, and Engine outage.
- **End-to-end** (`FullSimulationIntegrationTest`) — `@SpringBootTest` + a WireMock Engine: a full
  scripted game; the SSE ordering contract asserted by actually consuming the stream; and a 5xx run
  proving the retry fires (3 attempts) and the session ends `FAILED`. Awaitility throughout, no
  `Thread.sleep`.

## API

Paths follow REST conventions (plural resources, `/api/v1` versioning), so they differ from the
brief's shorthand `POST /games/{id}/move`. Same contract, conventional surface.

Engine:
- `POST /api/v1/games` — `{ "gameId": "<uuid>" }`, create a game
- `POST /api/v1/games/{id}/moves` — `{ "symbol": "X", "row": 0, "col": 0 }`, make a move
- `GET  /api/v1/games/{id}` — board + status

Session:
- `POST /api/v1/sessions` — create a session (also initializes the game in Engine)
- `GET  /api/v1/sessions/{id}/events` — SSE stream (open this **first**)
- `POST /api/v1/sessions/{id}/simulate` — start the match, returns `202 Accepted`
- `GET  /api/v1/sessions/{id}` — status, move history, and the current board

```bash
ID=$(curl -s -XPOST localhost:8081/api/v1/sessions | jq -r .sessionId)
curl -N localhost:8081/api/v1/sessions/$ID/events &        # subscribe first
curl -XPOST localhost:8081/api/v1/sessions/$ID/simulate    # 202, the game plays
curl -s  localhost:8081/api/v1/sessions/$ID | jq           # final state
```

## Design decisions

**Two services, drawn on bounded contexts.** The split is game rules (Engine) vs. session
orchestration and UX (Session), not technical layers. A third service (move generator, SSE layer,
history) would carve components out of a single context and add network hops and failure points
without buying decoupling. Inside Session that decoupling already comes from interfaces
(`MoveStrategy`, `EngineClient`) and packages, i.e. a modular monolith in one service. A further
split would only pay off if, say, the strategy became an ML/GPU service or SSE had to scale to 100k+
connections.

**No shared module.** Each service has its own `Symbol`/`GameStatus`; they talk over DTOs, so neither
couples to the other at compile time. The cost is two small duplicated enums, which I prefer over a
shared-types dependency that quietly turns two services back into one.

**Engine is the source of truth.** Session never mirrors the board. One session drives both players,
one move at a time on one thread, re-reading Engine's board after each move: single writer per game,
so the local view can't lag Engine and there is no reconciliation logic to get wrong.
`GET /sessions/{id}` still returns the board, replayed from the move history rather than stored.

**Per-game concurrency.** Engine serializes operations per game id by funnelling them through
`ConcurrentHashMap.compute`, which holds that key's lock for the duration of the action — the same
game can't interleave, while different games run in parallel (a global lock would kill throughput).
Using the map's own per-key locking means there's no separate lock map to grow unbounded. The board
lives behind a `Game` aggregate with no setters; the only mutation is `applyMove`, which validates
before it mutates (so a rejected move leaves the stored game untouched). The concurrency test fires
50 threads at one game and asserts exactly one wins.

**Errors: RFC 7807 plus a machine-readable `code`.** Engine returns `application/problem+json` with a
stable `code` (`cell-occupied`, `game-finished`, …). Session branches on that code, not on prose,
which is what separates a logical rejection from a transient failure.

**Resilience, and what is actually retried.** Session → Engine goes through a typed client with a
circuit breaker and retry. Transient failures retry with backoff: connection errors and Engine 5xx
(mapped to `EngineUnavailableException`). Logical 4xx (`EngineClientException`) never retry.
`makeMove` is retried despite mutating state: re-sending the same move to the same cell either applies
once (the request was lost) or is rejected as a duplicate (the response was lost). The second case
leaves a false-negative; an idempotency key would close it, but that is overkill for a restartable
in-memory simulation.

**Async simulation + SSE.** `POST /simulate` returns `202` and runs the match on a background pool,
off the HTTP thread. The browser opens the SSE stream before triggering simulate; otherwise the
opening moves fire before it is listening and are lost. Events are a sealed set (`SESSION_STARTED`,
`MOVE_MADE`, `GAME_OVER`, `SESSION_FAILED`), so a new event type means a new UI handler, never a
broken existing one. SSE rather than WebSocket because the flow is server → client only.

**Tracing.** Every request carries an `X-Request-Id` (generated if absent), put in MDC and forwarded
to Engine, so one match shows up under a single id across both services' logs.

## Trade-offs / what I'd add for production

- **Persistence** — state lives in `ConcurrentHashMap`; a restart loses every game. Add Postgres +
  Flyway.
- **No auth, single instance, permissive CORS** — no JWT, no rate limiting, one node; CORS is wide
  open for the dev UI. All dev-only.
- **Observability** — `X-Request-Id` + MDC instead of OpenTelemetry, and Actuator metrics only. In
  production I would add Micrometer → Prometheus and OTel tracing.
- **No idempotency keys** — see the retry note above.
