package com.flamingo.engine.domain;

import com.flamingo.engine.domain.exception.CellOccupiedException;
import com.flamingo.engine.domain.exception.GameAlreadyFinishedException;
import com.flamingo.engine.domain.exception.OutOfBoundsException;
import com.flamingo.engine.domain.exception.WrongTurnException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GameTest {

    private Game newGame() {
        return new Game(UUID.randomUUID());
    }

    // ─── happy paths ────────────────────────────────────────────────────────

    @Test
    void newGame_inProgress_andXMovesFirst() {
        Game g = newGame();
        assertThat(g.status()).isEqualTo(GameStatus.IN_PROGRESS);
        assertThat(g.nextToMove()).isEqualTo(Symbol.X);
        assertThat(g.version()).isZero();
    }

    @Test
    void applyMove_togglesTurnAndIncrementsVersion() {
        Game g = newGame();
        MoveResult r = g.applyMove(Symbol.X, 0, 0);

        assertThat(r.status()).isEqualTo(GameStatus.IN_PROGRESS);
        assertThat(r.nextToMove()).isEqualTo(Symbol.O);
        assertThat(r.version()).isEqualTo(1L);
        assertThat(r.history()).hasSize(1);
    }

    // ─── 8 winning lines ────────────────────────────────────────────────────

    static Stream<Arguments> winningLines() {
        // rows
        Arguments row0 = Arguments.of("row 0", new int[][]{{0,0},{1,0},{0,1},{1,1},{0,2}});
        Arguments row1 = Arguments.of("row 1", new int[][]{{1,0},{0,0},{1,1},{0,1},{1,2}});
        Arguments row2 = Arguments.of("row 2", new int[][]{{2,0},{0,0},{2,1},{0,1},{2,2}});
        // cols
        Arguments col0 = Arguments.of("col 0", new int[][]{{0,0},{0,1},{1,0},{1,1},{2,0}});
        Arguments col1 = Arguments.of("col 1", new int[][]{{0,1},{0,0},{1,1},{1,0},{2,1}});
        Arguments col2 = Arguments.of("col 2", new int[][]{{0,2},{0,0},{1,2},{1,0},{2,2}});
        // diagonals
        Arguments diag1 = Arguments.of("main diag", new int[][]{{0,0},{0,1},{1,1},{0,2},{2,2}});
        Arguments diag2 = Arguments.of("anti diag", new int[][]{{0,2},{0,0},{1,1},{1,0},{2,0}});
        return Stream.of(row0, row1, row2, col0, col1, col2, diag1, diag2);
    }

    @ParameterizedTest(name = "X wins on {0}")
    @MethodSource("winningLines")
    void xWins_onAllEightLines(String name, int[][] moves) {
        Game g = newGame();
        Symbol[] symbols = { Symbol.X, Symbol.O, Symbol.X, Symbol.O, Symbol.X };
        MoveResult last = null;
        for (int i = 0; i < moves.length; i++) {
            last = g.applyMove(symbols[i], moves[i][0], moves[i][1]);
        }
        assertThat(last.status()).isEqualTo(GameStatus.X_WON);
    }

    // ─── draw ───────────────────────────────────────────────────────────────

    @Test
    void draw_whenBoardFullWithNoWinner() {
        Game g = newGame();
        // X O X
        // X X O
        // O X O
        g.applyMove(Symbol.X, 0, 0);
        g.applyMove(Symbol.O, 0, 1);
        g.applyMove(Symbol.X, 0, 2);
        g.applyMove(Symbol.O, 1, 2);
        g.applyMove(Symbol.X, 1, 0);
        g.applyMove(Symbol.O, 2, 0);
        g.applyMove(Symbol.X, 1, 1);
        g.applyMove(Symbol.O, 2, 2);
        MoveResult last = g.applyMove(Symbol.X, 2, 1);

        assertThat(last.status()).isEqualTo(GameStatus.DRAW);
        assertThat(last.history()).hasSize(9);
    }

    // ─── invalid moves: one test per exception ──────────────────────────────

    @Test
    void cellOccupied_throwsCellOccupiedException() {
        Game g = newGame();
        g.applyMove(Symbol.X, 1, 1);
        assertThatThrownBy(() -> g.applyMove(Symbol.O, 1, 1))
                .isInstanceOf(CellOccupiedException.class);
    }

    @Test
    void wrongTurn_throwsWrongTurnException() {
        Game g = newGame();
        assertThatThrownBy(() -> g.applyMove(Symbol.O, 0, 0))
                .isInstanceOf(WrongTurnException.class);
    }

    @Test
    void outOfBounds_throwsOutOfBoundsException() {
        Game g = newGame();
        assertThatThrownBy(() -> g.applyMove(Symbol.X, 3, 0))
                .isInstanceOf(OutOfBoundsException.class);
        assertThatThrownBy(() -> g.applyMove(Symbol.X, 0, -1))
                .isInstanceOf(OutOfBoundsException.class);
    }

    @Test
    void moveAfterFinish_throwsGameAlreadyFinishedException() {
        Game g = newGame();
        // shortest X win
        g.applyMove(Symbol.X, 0, 0);
        g.applyMove(Symbol.O, 1, 0);
        g.applyMove(Symbol.X, 0, 1);
        g.applyMove(Symbol.O, 1, 1);
        g.applyMove(Symbol.X, 0, 2);
        assertThat(g.status()).isEqualTo(GameStatus.X_WON);
        assertThatThrownBy(() -> g.applyMove(Symbol.O, 2, 2))
                .isInstanceOf(GameAlreadyFinishedException.class);
    }
}
