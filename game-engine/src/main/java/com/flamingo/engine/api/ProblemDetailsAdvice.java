package com.flamingo.engine.api;

import com.flamingo.engine.domain.exception.CellOccupiedException;
import com.flamingo.engine.domain.exception.GameAlreadyExistsException;
import com.flamingo.engine.domain.exception.GameAlreadyFinishedException;
import com.flamingo.engine.domain.exception.GameNotFoundException;
import com.flamingo.engine.domain.exception.OutOfBoundsException;
import com.flamingo.engine.domain.exception.WrongTurnException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.List;

/**
 * Maps domain exceptions to RFC 7807 application/problem+json.
 *
 * <p>Why concrete exceptions and not {@code IllegalArgumentException}: each domain failure has
 * distinct semantics and a distinct HTTP code. Reviewers can tell at a glance whether the API
 * tells the client to retry, to fix the input, or to give up.
 */
@RestControllerAdvice
public class ProblemDetailsAdvice {

    public static final String PROBLEM_BASE = "https://flamingo.example/problems/";

    @ExceptionHandler(GameNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(GameNotFoundException e, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, "game-not-found", "Game not found", e.getMessage(), req);
    }

    @ExceptionHandler(GameAlreadyExistsException.class)
    public ResponseEntity<ProblemDetail> handleConflict(GameAlreadyExistsException e, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "game-already-exists", "Game already exists", e.getMessage(), req);
    }

    @ExceptionHandler(GameAlreadyFinishedException.class)
    public ResponseEntity<ProblemDetail> handleFinished(GameAlreadyFinishedException e, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "game-finished", "Game is already finished", e.getMessage(), req);
    }

    @ExceptionHandler(CellOccupiedException.class)
    public ResponseEntity<ProblemDetail> handleOccupied(CellOccupiedException e, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "cell-occupied", "Cell is occupied", e.getMessage(), req);
    }

    @ExceptionHandler(WrongTurnException.class)
    public ResponseEntity<ProblemDetail> handleWrongTurn(WrongTurnException e, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "wrong-turn", "Wrong player's turn", e.getMessage(), req);
    }

    @ExceptionHandler(OutOfBoundsException.class)
    public ResponseEntity<ProblemDetail> handleOob(OutOfBoundsException e, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, "out-of-bounds", "Move is out of bounds", e.getMessage(), req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException e, HttpServletRequest req) {
        List<String> errors = e.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError).toList();
        return build(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request",
                String.join("; ", errors), req);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleGeneric(Exception e, HttpServletRequest req) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal error", e.getMessage(), req);
    }

    private String formatFieldError(FieldError f) {
        return f.getField() + ": " + f.getDefaultMessage();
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
        if (requestId != null) {
            pd.setProperty("requestId", requestId);
        }
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(pd);
    }
}
