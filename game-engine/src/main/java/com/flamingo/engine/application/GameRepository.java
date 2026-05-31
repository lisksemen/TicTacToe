package com.flamingo.engine.application;

import com.flamingo.engine.domain.Game;

import java.util.UUID;
import java.util.function.BiFunction;

/**
 * Storage for {@link Game} aggregates, exposing one primitive: an atomic, per-key read-modify-write.
 * Every create / move / read goes through {@link #compute}, so concurrent operations on the same game
 * id are serialized on a single per-key lock while different games proceed in parallel. The in-memory
 * implementation backs this with {@link java.util.concurrent.ConcurrentHashMap#compute}, which already
 * locks per key — so there is no separate lock map to grow or evict.
 */
public interface GameRepository {

    /**
     * Atomically applies {@code action} to the game stored under {@code id} (or {@code null} if
     * absent) and stores the returned value. The action runs under the per-key lock, so it must be
     * short and must not block. Returning the same instance leaves the entry unchanged; returning a
     * new game stores it; throwing leaves the existing entry untouched.
     */
    Game compute(UUID id, BiFunction<UUID, Game, Game> action);
}
