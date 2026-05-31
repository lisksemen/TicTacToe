package com.flamingo.session.domain.strategy;

import com.flamingo.session.domain.BoardView;
import com.flamingo.session.domain.Position;
import com.flamingo.session.domain.Symbol;

/**
 * Choose a move for {@code forPlayer} given the full board state.
 *
 * <p>The interface intentionally hands over the entire {@link BoardView}, not a pre-filtered list
 * of empty cells: rule-based and minimax strategies need to see the opponent's positions to make
 * a decision. {@link com.flamingo.session.domain.strategy.RandomMoveStrategy} that doesn't care
 * just calls {@link BoardView#emptyCells()} internally.
 *
 * <p>Strategies are pure functions of board state — no I/O, no Engine calls — so each one is
 * unit-testable in isolation and can be swapped (Random → RuleBased → Minimax → ML) without
 * touching orchestration.
 */
public interface MoveStrategy {
    Position chooseMove(BoardView board, Symbol forPlayer);
}
