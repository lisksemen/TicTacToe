package com.flamingo.session.domain.strategy;

import com.flamingo.session.domain.BoardView;
import com.flamingo.session.domain.Position;
import com.flamingo.session.domain.Symbol;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RandomMoveStrategyTest {

    private final RandomMoveStrategy strategy = new RandomMoveStrategy();

    @Test
    void picksOnlyFromEmptyCellsOfBoard() {
        // Two cells already taken — strategy must never return them.
        Symbol[][] cells = {
                { Symbol.X,   null,        null },
                { null,        Symbol.O,  null },
                { null,        null,       null },
        };
        BoardView board = new BoardView(cells);

        Set<Position> picked = new HashSet<>();
        for (int i = 0; i < 400; i++) {
            Position p = strategy.chooseMove(board, Symbol.X);
            assertThat(board.isEmpty(p.row(), p.col()))
                    .as("never picks an occupied cell")
                    .isTrue();
            picked.add(p);
        }
        // Every pick must come from the empty set — a deterministic invariant, unlike "hits all 7".
        assertThat(picked).isSubsetOf(board.emptyCells());
    }

    @Test
    void singleEmptyCell_picksItDeterministically() {
        Symbol[][] oneLeft = {
                { Symbol.X, Symbol.O, Symbol.X },
                { Symbol.O, Symbol.X, Symbol.O },
                { Symbol.O, Symbol.X, null },
        };
        BoardView board = new BoardView(oneLeft);

        assertThat(strategy.chooseMove(board, Symbol.X)).isEqualTo(new Position(2, 2));
    }

    @Test
    void fullBoard_throws() {
        Symbol[][] full = {
                { Symbol.X, Symbol.O, Symbol.X },
                { Symbol.O, Symbol.X, Symbol.O },
                { Symbol.O, Symbol.X, Symbol.O },
        };
        assertThatThrownBy(() -> strategy.chooseMove(new BoardView(full), Symbol.X))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
