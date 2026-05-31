package com.flamingo.session.infrastructure.engine;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.flamingo.session.domain.Symbol;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EngineClientWireMockTest {

    private WireMockServer mock;
    private EngineClient client;

    @BeforeEach
    void up() {
        mock = new WireMockServer(wireMockConfig().dynamicPort());
        mock.start();
        client = new EngineClient(WebClient.builder(), "http://localhost:" + mock.port());
    }

    @AfterEach
    void down() {
        mock.stop();
    }

    @Test
    void createGame_ok_returnsBody() {
        UUID id = UUID.randomUUID();
        mock.stubFor(post(urlEqualTo("/api/v1/games"))
                .willReturn(aResponse().withStatus(201)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"gameId":"%s","status":"IN_PROGRESS","nextToMove":"X",
                                 "board":[[null,null,null],[null,null,null],[null,null,null]],"version":0}
                                """.formatted(id))));

        var resp = client.createGame(id);
        assertThat(resp.gameId()).isEqualTo(id);
        assertThat(resp.status().name()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void makeMove_cellOccupied_mapsToTypedException() {
        UUID id = UUID.randomUUID();
        mock.stubFor(post(urlEqualTo("/api/v1/games/" + id + "/moves"))
                .willReturn(aResponse().withStatus(409)
                        .withHeader("Content-Type", "application/problem+json")
                        .withBody("""
                                {"code":"cell-occupied","detail":"Cell (1,1) is already occupied",
                                 "title":"Cell is occupied","status":409}
                                """)));

        assertThatThrownBy(() -> client.makeMove(id, Symbol.X, 1, 1))
                .isInstanceOf(EngineClientException.class)
                .satisfies(t -> {
                    EngineClientException ex = (EngineClientException) t;
                    assertThat(ex.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.code()).isEqualTo(EngineErrorCode.CELL_OCCUPIED);
                });
    }

    @Test
    void makeMove_gameFinished_mapsToTypedException() {
        UUID id = UUID.randomUUID();
        mock.stubFor(post(urlMatching("/api/v1/games/" + id + "/moves"))
                .willReturn(aResponse().withStatus(409)
                        .withHeader("Content-Type", "application/problem+json")
                        .withBody("""
                                {"code":"game-finished","detail":"Game finished","status":409}
                                """)));

        assertThatThrownBy(() -> client.makeMove(id, Symbol.X, 0, 0))
                .isInstanceOfSatisfying(EngineClientException.class, ex ->
                        assertThat(ex.code()).isEqualTo(EngineErrorCode.GAME_FINISHED));
    }

    @Test
    void makeMove_5xx_mapsToRetryableException() {
        // Pure-Java instantiation skips Spring AOP, so @Retry is NOT applied here — this test only
        // asserts the mapping: a 5xx becomes EngineUnavailableException (the retryable type), as
        // opposed to a 4xx EngineClientException. That @Retry actually fires on this type is proven
        // end-to-end, with the full Spring context, by the integration test.
        UUID id = UUID.randomUUID();
        mock.stubFor(post(urlEqualTo("/api/v1/games/" + id + "/moves"))
                .willReturn(aResponse().withStatus(503)
                        .withHeader("Content-Type", "application/problem+json")
                        .withBody("{\"code\":\"internal-error\",\"detail\":\"down\",\"status\":503}")));

        assertThatThrownBy(() -> client.makeMove(id, Symbol.X, 0, 0))
                .isInstanceOfSatisfying(EngineUnavailableException.class, ex ->
                        assertThat(ex.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void unknownErrorCode_degradesToUnknown() {
        UUID id = UUID.randomUUID();
        mock.stubFor(post(urlEqualTo("/api/v1/games/" + id + "/moves"))
                .willReturn(aResponse().withStatus(400)
                        .withHeader("Content-Type", "application/problem+json")
                        .withBody("{\"code\":\"never-seen\",\"detail\":\"weird\",\"status\":400}")));

        assertThatThrownBy(() -> client.makeMove(id, Symbol.X, 0, 0))
                .isInstanceOfSatisfying(EngineClientException.class, ex ->
                        assertThat(ex.code()).isEqualTo(EngineErrorCode.UNKNOWN));
    }
}
