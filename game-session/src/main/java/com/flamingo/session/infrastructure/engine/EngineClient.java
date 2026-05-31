package com.flamingo.session.infrastructure.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.flamingo.session.domain.Symbol;
import com.flamingo.session.infrastructure.engine.dto.EngineCreateGameRequest;
import com.flamingo.session.infrastructure.engine.dto.EngineGameResponse;
import com.flamingo.session.infrastructure.engine.dto.EngineMoveRequest;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Synchronous WebClient wrapper around Engine, with Resilience4j retry + circuit breaker at the
 * method boundary (config in application.yml). Transient failures — connection errors and Engine
 * 5xx (mapped to {@link EngineUnavailableException}) — are retried with backoff; logical 4xx map to
 * {@link EngineClientException} and propagate immediately, because retrying a logic error never helps.
 */
@Component
public class EngineClient {

    private static final Logger log = LoggerFactory.getLogger(EngineClient.class);
    public static final String CB_NAME = "engine";

    private final WebClient http;

    public EngineClient(WebClient.Builder builder,
                        @Value("${engine.base-url}") String baseUrl) {
        this.http = builder.baseUrl(baseUrl).build();
    }

    @CircuitBreaker(name = CB_NAME)
    @Retry(name = CB_NAME)
    public EngineGameResponse createGame(UUID gameId) {
        return http.post()
                .uri("/api/v1/games")
                .header("X-Request-Id", currentRequestId())
                .bodyValue(new EngineCreateGameRequest(gameId))
                .retrieve()
                .onStatus(HttpStatusCode::isError, this::mapError)
                .bodyToMono(EngineGameResponse.class)
                .block();
    }

    /**
     * Safe to retry despite mutating state: a retry re-sends the same move to the same cell, so it
     * either applies once (request was lost) or is rejected as a duplicate (CELL_OCCUPIED/WRONG_TURN,
     * ack was lost). The latter leaves a false-negative — an idempotency key would close it (README).
     */
    @CircuitBreaker(name = CB_NAME)
    @Retry(name = CB_NAME)
    public EngineGameResponse makeMove(UUID gameId, Symbol symbol, int row, int col) {
        return http.post()
                .uri("/api/v1/games/{id}/moves", gameId)
                .header("X-Request-Id", currentRequestId())
                .bodyValue(new EngineMoveRequest(symbol, row, col))
                .retrieve()
                .onStatus(HttpStatusCode::isError, this::mapError)
                .bodyToMono(EngineGameResponse.class)
                .block();
    }

    private Mono<? extends Throwable> mapError(org.springframework.web.reactive.function.client.ClientResponse resp) {
        HttpStatus status = HttpStatus.resolve(resp.statusCode().value());
        if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
        HttpStatus finalStatus = status;
        return resp.bodyToMono(JsonNode.class).defaultIfEmpty(emptyNode())
                .map(body -> {
                    String code = body.path("code").asText(null);
                    String msg = body.path("detail").asText(body.path("message").asText("(no detail)"));
                    if (finalStatus.is5xxServerError()) {
                        // Transient: let @Retry have another go before we give up on the Engine.
                        log.warn("Engine {} (transient): {}", finalStatus.value(), msg);
                        return new EngineUnavailableException(finalStatus, msg);
                    }
                    // 4xx: a logical rejection. Surface the typed code; never retry.
                    log.warn("Engine error: status={} code={} msg={}", finalStatus.value(), code, msg);
                    return new EngineClientException(finalStatus, EngineErrorCode.fromWire(code), msg);
                });
    }

    private static JsonNode emptyNode() {
        return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
    }

    private static String currentRequestId() {
        String id = MDC.get("requestId");
        return id == null ? "" : id;
    }
}
