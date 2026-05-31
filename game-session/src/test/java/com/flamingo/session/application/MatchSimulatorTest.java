package com.flamingo.session.application;

import com.flamingo.session.domain.BoardView;
import com.flamingo.session.domain.GameStatus;
import com.flamingo.session.domain.Position;
import com.flamingo.session.domain.Session;
import com.flamingo.session.domain.SessionStatus;
import com.flamingo.session.domain.Symbol;
import com.flamingo.session.domain.strategy.MoveStrategy;
import com.flamingo.session.infrastructure.engine.EngineClient;
import com.flamingo.session.infrastructure.engine.EngineClientException;
import com.flamingo.session.infrastructure.engine.EngineErrorCode;
import com.flamingo.session.infrastructure.engine.dto.EngineGameResponse;
import com.flamingo.session.infrastructure.sse.GameEvent;
import com.flamingo.session.infrastructure.sse.SseEventBus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Drives a whole match synchronously through a hand-written fake Engine — no executor, no HTTP,
 * no waiting. This covers the loop logic that the full {@code @SpringBootTest} flow exercises only
 * end-to-end: turn progression, terminal detection across all outcomes, a clean stop on
 * GAME_FINISHED, an unexpected 4xx treated as fatal, and Engine outage.
 */
class MatchSimulatorTest {

    private static final Clock CLOCK = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
    private static final MoveStrategy FIRST_EMPTY = (board, symbol) -> board.emptyCells().get(0);

    @Test
    void playsAFullGameToTerminalState() {
        FakeEngineClient engine = new FakeEngineClient();
        engine.terminalAfter = 5;
        engine.terminalStatus = GameStatus.X_WON;
        RecordingEventBus events = new RecordingEventBus();
        Session session = new Session(UUID.randomUUID(), Instant.now(CLOCK));

        new MatchSimulator(engine, events, FIRST_EMPTY, CLOCK, 0).play(session);

        assertThat(session.status()).isEqualTo(SessionStatus.FINISHED);
        assertThat(session.gameStatus()).isEqualTo(GameStatus.X_WON);
        assertThat(session.historySize()).isEqualTo(5);
        assertThat(engine.moveCalls).isEqualTo(5);
        // turns alternate X, O, X, O, X
        assertThat(session.history()).extracting(r -> r.symbol())
                .containsExactly(Symbol.X, Symbol.O, Symbol.X, Symbol.O, Symbol.X);
        assertThat(events.published).last().isInstanceOf(GameEvent.GameOver.class);
        assertThat(events.completed).isTrue();
    }

    @ParameterizedTest(name = "{0} after {1} moves")
    @CsvSource({"X_WON,5", "O_WON,6", "DRAW,9"})
    void playsToEachTerminalOutcome(GameStatus outcome, int moves) {
        FakeEngineClient engine = new FakeEngineClient();
        engine.terminalAfter = moves;
        engine.terminalStatus = outcome;
        RecordingEventBus events = new RecordingEventBus();
        Session session = new Session(UUID.randomUUID(), Instant.now(CLOCK));

        new MatchSimulator(engine, events, FIRST_EMPTY, CLOCK, 0).play(session);

        assertThat(session.status()).isEqualTo(SessionStatus.FINISHED);
        assertThat(session.gameStatus()).isEqualTo(outcome);
        assertThat(session.historySize()).isEqualTo(moves);
        assertThat(events.published).last().isInstanceOf(GameEvent.GameOver.class);
        assertThat(events.completed).isTrue();
    }

    @Test
    void onGameFinished_stopsCleanlyWithoutFailing() {
        FakeEngineClient engine = new FakeEngineClient();
        engine.failNextMoveWith = new EngineClientException(HttpStatus.CONFLICT, EngineErrorCode.GAME_FINISHED, "done");
        RecordingEventBus events = new RecordingEventBus();
        Session session = new Session(UUID.randomUUID(), Instant.now(CLOCK));

        new MatchSimulator(engine, events, FIRST_EMPTY, CLOCK, 0).play(session);

        // GAME_FINISHED is not a failure: the session was never marked FAILED.
        assertThat(session.status()).isNotEqualTo(SessionStatus.FAILED);
        assertThat(events.published).noneMatch(e -> e instanceof GameEvent.SessionFailed);
    }

    @Test
    void onUnexpectedRejection_marksSessionFailed() {
        // With a single writer CELL_OCCUPIED is unreachable in practice; if Engine ever returns an
        // unexpected 4xx we treat it as fatal rather than pretending to reconcile.
        FakeEngineClient engine = new FakeEngineClient();
        engine.failNextMoveWith = new EngineClientException(HttpStatus.CONFLICT, EngineErrorCode.CELL_OCCUPIED, "taken");
        RecordingEventBus events = new RecordingEventBus();
        Session session = new Session(UUID.randomUUID(), Instant.now(CLOCK));

        new MatchSimulator(engine, events, FIRST_EMPTY, CLOCK, 0).play(session);

        assertThat(session.status()).isEqualTo(SessionStatus.FAILED);
        assertThat(events.published).last().isInstanceOf(GameEvent.SessionFailed.class);
    }

    @Test
    void onEngineOutage_marksSessionFailed() {
        FakeEngineClient engine = new FakeEngineClient();
        engine.failNextMoveWith = new RuntimeException("connection refused");
        RecordingEventBus events = new RecordingEventBus();
        Session session = new Session(UUID.randomUUID(), Instant.now(CLOCK));

        new MatchSimulator(engine, events, FIRST_EMPTY, CLOCK, 0).play(session);

        assertThat(session.status()).isEqualTo(SessionStatus.FAILED);
        assertThat(session.failureReason()).contains("Engine unavailable");
        assertThat(events.published).last().isInstanceOf(GameEvent.SessionFailed.class);
        assertThat(events.completed).isTrue();
    }

    // --- fakes -------------------------------------------------------------------------------

    /** In-memory stand-in for Engine: applies picks to a real board and scripts the terminal state. */
    private static final class FakeEngineClient extends EngineClient {
        final Symbol[][] board = new Symbol[3][3];
        int moveCalls;
        int terminalAfter = Integer.MAX_VALUE;
        GameStatus terminalStatus = GameStatus.IN_PROGRESS;
        RuntimeException failNextMoveWith;
        private long version;

        FakeEngineClient() {
            super(WebClient.builder(), "http://unused");
        }

        @Override
        public EngineGameResponse makeMove(UUID gameId, Symbol symbol, int row, int col) {
            moveCalls++;
            if (failNextMoveWith != null) {
                RuntimeException e = failNextMoveWith;
                failNextMoveWith = null;
                throw e;
            }
            board[row][col] = symbol;
            GameStatus status = filled() >= terminalAfter ? terminalStatus : GameStatus.IN_PROGRESS;
            return response(gameId, status);
        }

        private int filled() {
            int n = 0;
            for (Symbol[] r : board) for (Symbol s : r) if (s != null) n++;
            return n;
        }

        private EngineGameResponse response(UUID gameId, GameStatus status) {
            String[][] wire = new String[3][3];
            for (int r = 0; r < 3; r++)
                for (int c = 0; c < 3; c++)
                    wire[r][c] = board[r][c] == null ? null : board[r][c].name();
            return new EngineGameResponse(gameId, status, Symbol.X, wire, version++);
        }
    }

    /** Captures published events instead of writing to SSE emitters. */
    private static final class RecordingEventBus extends SseEventBus {
        final List<GameEvent> published = new ArrayList<>();
        boolean completed;

        @Override
        public void publish(UUID sessionId, GameEvent event) {
            published.add(event);
        }

        @Override
        public void complete(UUID sessionId) {
            completed = true;
        }
    }
}
