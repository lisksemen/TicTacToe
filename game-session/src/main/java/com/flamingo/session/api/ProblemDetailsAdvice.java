package com.flamingo.session.api;

import com.flamingo.session.infrastructure.engine.EngineClientException;
import com.flamingo.session.infrastructure.engine.EngineUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class ProblemDetailsAdvice {

    public static final String PROBLEM_BASE = "https://flamingo.example/problems/";

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(NoSuchElementException e, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, "session-not-found", "Session not found", e.getMessage(), req);
    }

    @ExceptionHandler(EngineClientException.class)
    public ResponseEntity<ProblemDetail> handleEngine(EngineClientException e, HttpServletRequest req) {
        // A logical rejection from Engine (4xx). 502: upstream answered, but with an error.
        return build(HttpStatus.BAD_GATEWAY, "engine-failure",
                "Engine failure", e.getMessage(), req);
    }

    @ExceptionHandler({EngineUnavailableException.class, CallNotPermittedException.class})
    public ResponseEntity<ProblemDetail> handleEngineDown(RuntimeException e, HttpServletRequest req) {
        // Engine 5xx after retries, or the circuit breaker is open. 503: try again later.
        return build(HttpStatus.SERVICE_UNAVAILABLE, "engine-unavailable",
                "Engine temporarily unavailable", e.getMessage(), req);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleGeneric(Exception e, HttpServletRequest req) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal error", e.getMessage(), req);
    }

    private ResponseEntity<ProblemDetail> build(HttpStatus status, String code, String title, String detail,
                                                HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(PROBLEM_BASE + code));
        pd.setTitle(title);
        pd.setInstance(URI.create(req.getRequestURI()));
        pd.setProperty("code", code);
        pd.setProperty("timestamp", Instant.now().toString());
        String requestId = MDC.get("requestId");
        if (requestId != null) pd.setProperty("requestId", requestId);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(pd);
    }
}
