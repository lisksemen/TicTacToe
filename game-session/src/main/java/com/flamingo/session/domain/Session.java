package com.flamingo.session.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Session holds projection state for the UI (history + status). The board itself is owned by
 * Engine — Session never tries to mirror it. This makes desynchronization impossible by design.
 */
public final class Session {

    private final UUID id;
    private final Instant createdAt;
    private final List<MoveRecord> history = new ArrayList<>();
    private SessionStatus status;
    private GameStatus gameStatus;
    private String failureReason;

    public Session(UUID id, Instant createdAt) {
        this.id = id;
        this.createdAt = createdAt;
        this.status = SessionStatus.CREATED;
        this.gameStatus = GameStatus.IN_PROGRESS;
    }

    public synchronized void markRunning() {
        this.status = SessionStatus.RUNNING;
    }

    public synchronized void recordMove(MoveRecord move, GameStatus engineStatus) {
        history.add(move);
        this.gameStatus = engineStatus;
        if (engineStatus.isTerminal()) {
            this.status = SessionStatus.FINISHED;
        }
    }

    public synchronized void markFailed(String reason) {
        this.status = SessionStatus.FAILED;
        this.failureReason = reason;
    }

    public UUID id() { return id; }
    public Instant createdAt() { return createdAt; }
    public synchronized SessionStatus status() { return status; }
    public synchronized GameStatus gameStatus() { return gameStatus; }
    public synchronized List<MoveRecord> history() { return Collections.unmodifiableList(new ArrayList<>(history)); }
    public synchronized String failureReason() { return failureReason; }
    public synchronized int historySize() { return history.size(); }

    /**
     * Consistent point-in-time view of the session, captured under one lock. The DTO layer builds
     * its response from this rather than calling the accessors one by one, so a {@code GET} can't
     * observe a half-applied move (e.g. status FINISHED while history still lags).
     */
    public synchronized View toView() {
        return new View(id, createdAt, status, gameStatus, failureReason, List.copyOf(history));
    }

    public record View(UUID id, Instant createdAt, SessionStatus status, GameStatus gameStatus,
                       String failureReason, List<MoveRecord> history) {}
}
