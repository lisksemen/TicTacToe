package com.flamingo.session.domain.strategy;

import com.flamingo.session.domain.BoardView;
import com.flamingo.session.domain.Position;
import com.flamingo.session.domain.Symbol;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class RandomMoveStrategy implements MoveStrategy {

    @Override
    public Position chooseMove(BoardView board, Symbol forPlayer) {
        List<Position> empty = board.emptyCells();
        if (empty.isEmpty()) {
            throw new IllegalArgumentException("No empty cells on board");
        }
        return empty.get(ThreadLocalRandom.current().nextInt(empty.size()));
    }
}
