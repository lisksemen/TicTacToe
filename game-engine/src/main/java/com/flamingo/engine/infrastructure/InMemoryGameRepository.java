package com.flamingo.engine.infrastructure;

import com.flamingo.engine.application.GameRepository;
import com.flamingo.engine.domain.Game;
import org.springframework.stereotype.Repository;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiFunction;

@Repository
public class InMemoryGameRepository implements GameRepository {

    private final ConcurrentMap<UUID, Game> store = new ConcurrentHashMap<>();

    @Override
    public Game compute(UUID id, BiFunction<UUID, Game, Game> action) {
        // ConcurrentHashMap.compute holds this key's bin lock for the duration of the action,
        // giving per-game mutual exclusion without a separate lock map.
        return store.compute(id, action);
    }
}
