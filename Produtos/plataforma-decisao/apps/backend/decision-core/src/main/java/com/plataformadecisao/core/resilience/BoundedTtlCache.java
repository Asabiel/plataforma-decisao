package com.plataformadecisao.core.resilience;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Cache LRU em memória com capacidade máxima e TTL explícito (sem dependências externas).
 */
public final class BoundedTtlCache<K, V> {

    private record CacheEntry<V>(V value, Instant expiresAt) {
        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }

    private final int maxSize;
    private final Duration defaultTtl;
    private final Clock clock;
    private final LinkedHashMap<K, CacheEntry<V>> entries;

    public BoundedTtlCache(int maxSize, Duration defaultTtl) {
        this(maxSize, defaultTtl, Clock.systemUTC());
    }

    public BoundedTtlCache(int maxSize, Duration defaultTtl, Clock clock) {
        if (maxSize < 1) {
            throw new IllegalArgumentException("maxSize deve ser >= 1");
        }
        Objects.requireNonNull(defaultTtl, "defaultTtl é obrigatório");
        if (defaultTtl.isNegative()) {
            throw new IllegalArgumentException("defaultTtl não pode ser negativo");
        }
        this.maxSize = maxSize;
        this.defaultTtl = defaultTtl;
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório");
        this.entries = new LinkedHashMap<K, CacheEntry<V>>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, CacheEntry<V>> eldest) {
                return size() > BoundedTtlCache.this.maxSize;
            }
        };
    }

    public synchronized Optional<V> get(K key) {
        Objects.requireNonNull(key, "key é obrigatória");
        CacheEntry<V> entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.isExpired(clock.instant())) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    public synchronized void put(K key, V value) {
        put(key, value, defaultTtl);
    }

    public synchronized void put(K key, V value, Duration ttl) {
        Objects.requireNonNull(key, "key é obrigatória");
        Objects.requireNonNull(value, "value é obrigatório");
        Objects.requireNonNull(ttl, "ttl é obrigatório");
        if (ttl.isZero() || ttl.isNegative()) {
            entries.remove(key);
            return;
        }
        entries.put(key, new CacheEntry<>(value, clock.instant().plus(ttl)));
    }

    /**
     * Registra uma chave se ela ainda não existir ou já estiver expirada.
     *
     * @return {@code true} se foi registrada agora (primeira vez); {@code false} se já existia válida (duplicata)
     */
    public synchronized boolean putIfAbsentValid(K key, V value) {
        Objects.requireNonNull(key, "key é obrigatória");
        Objects.requireNonNull(value, "value é obrigatório");
        Instant now = clock.instant();
        CacheEntry<V> existing = entries.get(key);
        if (existing != null && !existing.isExpired(now)) {
            return false;
        }
        if (defaultTtl.isZero()) {
            entries.remove(key);
            return true;
        }
        entries.put(key, new CacheEntry<>(value, now.plus(defaultTtl)));
        return true;
    }

    public synchronized void invalidate(K key) {
        Objects.requireNonNull(key, "key é obrigatória");
        entries.remove(key);
    }

    public synchronized void invalidateAll() {
        entries.clear();
    }

    public synchronized int size() {
        Instant now = clock.instant();
        entries.entrySet().removeIf(e -> e.getValue().isExpired(now));
        return entries.size();
    }
}
