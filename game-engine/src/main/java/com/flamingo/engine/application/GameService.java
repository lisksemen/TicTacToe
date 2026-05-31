package com.flamingo.engine.application;

import com.flamingo.engine.domain.Game;
import com.flamingo.engine.domain.MoveResult;
import com.flamingo.engine.domain.Symbol;
import com.flamingo.engine.domain.exception.GameAlreadyExistsException;
import com.flamingo.engine.domain.exception.GameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;

/**
 * Coordinates access to {@link Game} aggregates. All concurrency is handled by funnelling every
 * create / move / read through {@link GameRepository#compute}, which serializes operations per game
 * id (and lets different games run in parallel). Leaning on the store's own per-key locking means
 * there is no separate lock map — and therefore none of the unbounded-growth problem a side lock map
 * would have had.
 *
 * <p>Why not optimistic locking via {@code version}: for a single-node in-memory store the per-key
 * lock is simpler and sufficient. The {@code version} field on {@link Game} is kept for a future move
 * to Postgres with optimistic concurrency.
 *
 * <p>This is correct only because {@link Game#applyMove} validates before it mutates: if it throws,
 * it threw during validation with no state changed, so {@code compute} leaves the stored game intact.
 */
@Service
public class GameService {

    private final GameRepository repository;
    private final Clock clock;

    public GameService(GameRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public MoveResult createGame(UUID id) {
        MoveResult[] created = new MoveResult[1];
        repository.compute(id, (key, existing) -> {
            if (existing != null) {
                throw new GameAlreadyExistsException(id);
            }
            Game game = new Game(id, clock);
            created[0] = game.snapshot();
            return game;
        });
        return created[0];
    }

    public MoveResult makeMove(UUID id, Symbol symbol, int row, int col) {
        MoveResult[] result = new MoveResult[1];
        repository.compute(id, (key, game) -> {
            if (game == null) {
                throw new GameNotFoundException(id);
            }
            result[0] = game.applyMove(symbol, row, col);
            return game;
        });
        return result[0];
    }

    public MoveResult getGame(UUID id) {
        MoveResult[] snapshot = new MoveResult[1];
        repository.compute(id, (key, game) -> {
            if (game == null) {
                throw new GameNotFoundException(id);
            }
            snapshot[0] = game.snapshot(); // consistent read taken under the per-key lock
            return game;                   // unchanged
        });
        return snapshot[0];
    }
}
