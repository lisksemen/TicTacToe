package com.flamingo.session.application;

import com.flamingo.session.domain.BoardView;
import com.flamingo.session.domain.MoveRecord;
import com.flamingo.session.domain.Position;
import com.flamingo.session.domain.Session;
import com.flamingo.session.domain.Symbol;
import com.flamingo.session.domain.strategy.MoveStrategy;
import com.flamingo.session.infrastructure.engine.EngineClient;
import com.flamingo.session.infrastructure.engine.EngineClientException;
import com.flamingo.session.infrastructure.engine.EngineErrorCode;
import com.flamingo.session.infrastructure.engine.dto.EngineGameResponse;
import com.flamingo.session.infrastructure.sse.GameEvent;
import com.flamingo.session.infrastructure.sse.SseEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Plays a single match to completion, synchronously: strategy → Engine.makeMove → record →
 * publish SSE → small delay → repeat. Runs on whatever thread calls {@link #play(Session)};
 * {@link SimulationOrchestrator} is what moves it off the HTTP thread.
 *
 * <p>Single writer per game: one thread sends moves one at a time, re-reading Engine's board after
 * each. The local view can't lag Engine, so there's no CELL_OCCUPIED reconciliation — it's only
 * reachable with a second writer, which the design (one session drives both players) rules out.
 *
 * <p>GAME_FINISHED stops the loop cleanly; any other 4xx / unknown / Engine outage fails the session.
 */
@Service
public class MatchSimulator {

    private static final Logger log = LoggerFactory.getLogger(MatchSimulator.class);

    private final EngineClient engineClient;
    private final SseEventBus events;
    private final MoveStrategy strategy;
    private final Clock clock;
    private final long stepDelayMs;

    public MatchSimulator(EngineClient engineClient,
                          SseEventBus events,
                          MoveStrategy strategy,
                          Clock clock,
                          @Value("${simulation.step-delay-ms:500}") long stepDelayMs) {
        this.engineClient = engineClient;
        this.events = events;
        this.strategy = strategy;
        this.clock = clock;
        this.stepDelayMs = stepDelayMs;
    }

    /** Plays the match to a terminal state or failure. Never throws — failures land on the session. */
    public void play(Session session) {
        UUID sessionId = session.id();
        try {
            session.markRunning();
            events.publish(sessionId, new GameEvent.SessionStarted(sessionId));

            Symbol turn = Symbol.X;
            BoardView board = BoardView.empty();
            int moveIndex = 0;

            while (true) {
                MoveOutcome outcome = sendMove(session, turn, board);
                if (outcome == null) return; // session already FAILED or game already terminal

                EngineGameResponse resp = outcome.response();
                Position played = outcome.played();
                board = BoardView.fromStrings(resp.board()); // sync from source of truth

                MoveRecord rec = new MoveRecord(moveIndex, turn, played.row(), played.col(), Instant.now(clock));
                session.recordMove(rec, resp.status());

                events.publish(sessionId, new GameEvent.MoveMade(
                        sessionId, moveIndex, turn, played.row(), played.col(), resp.board(), resp.status()));

                if (resp.status().isTerminal()) {
                    events.publish(sessionId, new GameEvent.GameOver(sessionId, resp.status(), session.status()));
                    events.complete(sessionId);
                    return;
                }

                turn = turn.opposite();
                moveIndex++;

                if (stepDelayMs > 0) Thread.sleep(stepDelayMs);
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            fail(session, "Simulation interrupted");
        } catch (Exception e) {
            log.error("Unexpected error in simulation {}", sessionId, e);
            fail(session, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private MoveOutcome sendMove(Session session, Symbol turn, BoardView board) {
        if (board.emptyCells().isEmpty()) {
            fail(session, "No empty cells but game is not terminal");
            return null;
        }
        Position pick = strategy.chooseMove(board, turn);
        try {
            EngineGameResponse resp = engineClient.makeMove(session.id(), turn, pick.row(), pick.col());
            return new MoveOutcome(resp, pick);
        } catch (EngineClientException ex) {
            if (ex.code() == EngineErrorCode.GAME_FINISHED) {
                log.info("Engine reports game already finished for {}", session.id());
                return null;
            }
            fail(session, "Engine rejected move: " + ex.code() + " - " + ex.getMessage());
            return null;
        } catch (RuntimeException ex) {
            fail(session, "Engine unavailable: " + ex.getClass().getSimpleName() + " - " + ex.getMessage());
            return null;
        }
    }

    private void fail(Session session, String reason) {
        session.markFailed(reason);
        events.publish(session.id(), new GameEvent.SessionFailed(session.id(), reason));
        events.complete(session.id());
    }

    private record MoveOutcome(EngineGameResponse response, Position played) {}
}
