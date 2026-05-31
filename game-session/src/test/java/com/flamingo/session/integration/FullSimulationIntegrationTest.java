package com.flamingo.session.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end over the real HTTP + async + Spring-AOP stack, with Engine faked by WireMock:
 * <ul>
 *   <li>the happy path drives a scripted 5-move game to a terminal status and asserts the history;</li>
 *   <li>the SSE test proves the subscribe-before-simulate ordering contract by actually consuming
 *       {@code GET /events} and asserting the event sequence;</li>
 *   <li>the failure test makes Engine return 5xx and asserts the retry actually fires (3 attempts)
 *       and the outage surfaces as {@code sessionStatus = FAILED}.</li>
 * </ul>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"simulation.step-delay-ms=10"})
class FullSimulationIntegrationTest {

    static WireMockServer engine;

    @LocalServerPort int port;

    private final RestTemplate http = new RestTemplateBuilder()
            .setConnectTimeout(Duration.ofSeconds(2))
            .setReadTimeout(Duration.ofSeconds(2))
            .build();

    @BeforeAll
    static void startEngine() {
        engine = new WireMockServer(wireMockConfig().dynamicPort());
        engine.start();
    }

    @AfterAll
    static void stopEngine() {
        engine.stop();
    }

    @BeforeEach
    void resetEngine() {
        engine.resetAll();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("engine.base-url", () -> "http://localhost:" + engine.port());
    }

    private String sessionsBase() {
        return "http://localhost:" + port + "/api/v1/sessions";
    }

    @Test
    void fullGame_endsInTerminalState_andHistoryReflectsEachMove() {
        scriptXWinsGame();

        UUID sessionId = createSession();
        assertThat(triggerSimulate(sessionId)).isEqualTo(202);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            Map<?, ?> body = getSession(sessionId);
            assertThat(body).extracting("gameStatus").isEqualTo("X_WON");
            assertThat(body).extracting("sessionStatus").isEqualTo("FINISHED");
            assertThat((List<?>) body.get("moves")).hasSize(5);
            // GET now also surfaces the reconstructed board (top row filled with X).
            assertThat((List<?>) body.get("board")).isNotNull();
        });

        engine.verify(5, movesPattern());
    }

    @Test
    void sseStream_deliversEventsInOrder_whenSubscribedBeforeSimulate() throws Exception {
        scriptXWinsGame();
        UUID sessionId = createSession();

        List<String> events = new CopyOnWriteArrayList<>();
        CountDownLatch subscribed = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);

        // Open the SSE stream FIRST, on a background reader, and wait for the SUBSCRIBED priming event.
        Thread reader = new Thread(() -> readSse(sessionId, events, subscribed, finished), "sse-reader");
        reader.setDaemon(true);
        reader.start();

        assertThat(subscribed.await(5, TimeUnit.SECONDS))
                .as("UI must be subscribed before simulate is triggered").isTrue();

        assertThat(triggerSimulate(sessionId)).isEqualTo(202);

        assertThat(finished.await(10, TimeUnit.SECONDS)).as("stream should reach GAME_OVER").isTrue();
        reader.join(2000);

        assertThat(events).first().isEqualTo("SUBSCRIBED");
        assertThat(events).last().isEqualTo("GAME_OVER");
        assertThat(events).filteredOn("MOVE_MADE"::equals).hasSize(5);
        assertThat(events).containsSubsequence("SUBSCRIBED", "SESSION_STARTED", "MOVE_MADE", "GAME_OVER");
    }

    @Test
    void engineKeeps5xx_retriesThenMarksSessionFailed() {
        // Game creation succeeds; every move returns 503 so @Retry fires and ultimately gives up.
        engine.stubFor(post(urlEqualTo("/api/v1/games"))
                .willReturn(okJson("""
                        {"status":"IN_PROGRESS","nextToMove":"X",
                         "board":[[null,null,null],[null,null,null],[null,null,null]],"version":0}""")
                        .withStatus(201)));
        engine.stubFor(post(urlMatching("/api/v1/games/.*/moves"))
                .willReturn(aResponse().withStatus(503)
                        .withHeader("Content-Type", "application/problem+json")
                        .withBody("{\"code\":\"internal-error\",\"detail\":\"engine down\",\"status\":503}")));

        UUID sessionId = createSession();
        assertThat(triggerSimulate(sessionId)).isEqualTo(202);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            Map<?, ?> body = getSession(sessionId);
            assertThat(body).extracting("sessionStatus").isEqualTo("FAILED");
            assertThat((String) body.get("failureReason")).contains("Engine unavailable");
        });

        // max-attempts = 3 => the single move was attempted exactly 3 times before failing.
        engine.verify(3, movesPattern());
    }

    // --- helpers -----------------------------------------------------------------------------

    /** Scripts a deterministic 5-move game where X wins the top row; each /moves call advances state. */
    private void scriptXWinsGame() {
        engine.stubFor(post(urlEqualTo("/api/v1/games"))
                .willReturn(okJson("""
                        {"status":"IN_PROGRESS","nextToMove":"X",
                         "board":[[null,null,null],[null,null,null],[null,null,null]],"version":0}""")
                        .withStatus(201)));

        String[] scripted = {
                """
                {"status":"IN_PROGRESS","nextToMove":"O","board":[["X",null,null],[null,null,null],[null,null,null]],"version":1}""",
                """
                {"status":"IN_PROGRESS","nextToMove":"X","board":[["X",null,null],["O",null,null],[null,null,null]],"version":2}""",
                """
                {"status":"IN_PROGRESS","nextToMove":"O","board":[["X","X",null],["O",null,null],[null,null,null]],"version":3}""",
                """
                {"status":"IN_PROGRESS","nextToMove":"X","board":[["X","X",null],["O","O",null],[null,null,null]],"version":4}""",
                """
                {"status":"X_WON","nextToMove":"X","board":[["X","X","X"],["O","O",null],[null,null,null]],"version":5}"""
        };
        String[] states = {com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED, "m2", "m3", "m4", "m5"};
        for (int i = 0; i < scripted.length; i++) {
            String next = (i < scripted.length - 1) ? states[i + 1] : "done";
            engine.stubFor(post(urlMatching("/api/v1/games/.*/moves")).inScenario("play")
                    .whenScenarioStateIs(states[i])
                    .willReturn(okJson(scripted[i]))
                    .willSetStateTo(next));
        }
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder okJson(String body) {
        return aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body);
    }

    private static RequestPatternBuilder movesPattern() {
        return new RequestPatternBuilder(com.github.tomakehurst.wiremock.http.RequestMethod.POST,
                urlMatching("/api/v1/games/.*/moves"));
    }

    private UUID createSession() {
        ResponseEntity<Map> create = http.postForEntity(sessionsBase(), null, Map.class);
        assertThat(create.getStatusCode().value()).isEqualTo(201);
        return UUID.fromString((String) create.getBody().get("sessionId"));
    }

    private int triggerSimulate(UUID sessionId) {
        return http.postForEntity(sessionsBase() + "/" + sessionId + "/simulate", null, Void.class)
                .getStatusCode().value();
    }

    private Map<?, ?> getSession(UUID sessionId) {
        return http.getForEntity(sessionsBase() + "/" + sessionId, Map.class).getBody();
    }

    /** Reads raw text/event-stream, records each {@code event:} name, signals SUBSCRIBED and the terminal event. */
    private void readSse(UUID sessionId, List<String> events, CountDownLatch subscribed, CountDownLatch finished) {
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create(
                    sessionsBase() + "/" + sessionId + "/events").toURL().openConnection();
            conn.setRequestProperty("Accept", "text/event-stream");
            conn.setReadTimeout(9000);
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (!line.startsWith("event:")) continue;
                    String name = line.substring("event:".length()).trim();
                    events.add(name);
                    if ("SUBSCRIBED".equals(name)) subscribed.countDown();
                    if ("GAME_OVER".equals(name) || "SESSION_FAILED".equals(name)) {
                        finished.countDown();
                        return;
                    }
                }
            }
        } catch (Exception e) {
            // Let the latches time out; the assertions will report the failure.
        }
    }
}
