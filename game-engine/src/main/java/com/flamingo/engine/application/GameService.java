package com.flamingo.engine.application;

import com.flamingo.engine.domain.Game;
import com.flamingo.engine.domain.MoveResult;
import com.flamingo.engine.domain.Symbol;
import com.flamingo.engine.domain.exception.GameAlreadyExistsException;
import com.flamingo.engine.domain.exception.GameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Orchestrates Game aggregate access with per-game striped locking.
 *
 * <p>Why striped (not a global lock): a global lock would serialize all games and kill throughput.
 * Why intrinsic locks (not optimistic via {@code version}): in-memory store, no real distributed
 * consistency need — keep it simple. The {@code version} field on {@link Game} is kept for forward
 * compatibility if we ever migrate to Postgres + optimistic locking.
 *
 * <p>Known leak: {@code locks} map grows without eviction. For production we'd back it with a
 * Caffeine cache with TTL or remove the lock when the game is deleted. Acceptable for an in-memory
 * assignment; called out in the README.
 */
@Service
public class GameService {

    private final GameRepository repository;
    private final Clock clock;
    private final ConcurrentMap<UUID, Object> locks = new ConcurrentHashMap<>();

    public GameService(GameRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public MoveResult createGame(UUID id) {
        if (repository.exists(id)) {
            throw new GameAlreadyExistsException(id);
        }
        Object lock = locks.computeIfAbsent(id, k -> new Object());
        synchronized (lock) {
            if (repository.exists(id)) {
                throw new GameAlreadyExistsException(id);
            }
            Game g = new Game(id, clock);
            repository.save(g);
            return g.snapshot();
        }
    }

    public MoveResult makeMove(UUID id, Symbol symbol, int row, int col) {
        Object lock = locks.computeIfAbsent(id, k -> new Object());
        synchronized (lock) {
            Game game = repository.findById(id).orElseThrow(() -> new GameNotFoundException(id));
            return game.applyMove(symbol, row, col);
        }
    }

    public MoveResult getGame(UUID id) {
        return repository.findById(id)
                .map(Game::snapshot)
                .orElseThrow(() -> new GameNotFoundException(id));
    }
}
