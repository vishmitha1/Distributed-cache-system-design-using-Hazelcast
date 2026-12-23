package com.example.tokencluster.persistence;

import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * This laptop's H2 copy of all tokens (the free-edition replacement for Hazelcast Persistence).
 * <p>
 * Every write goes through ONE thread. The entry listener and the startup catch-up both save
 * tokens; with a single writer the "is it newer than what I have?" check and the save can never
 * interleave, so an older version can never overwrite a newer one. It also keeps H2 I/O off the
 * Hazelcast event threads.
 */
@Component
public class LocalTokenStore {

    private static final Logger log = LoggerFactory.getLogger(LocalTokenStore.class);

    private final TokenRepository repository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tx;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "h2-writer");
        t.setDaemon(true);
        return t;
    });

    public LocalTokenStore(TokenRepository repository, ObjectMapper objectMapper, PlatformTransactionManager txManager) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.tx = new TransactionTemplate(txManager);
    }

    /** Queues the save; completes with true when the token was newer and got written. */
    public CompletableFuture<Boolean> saveIfNewerAsync(Token token) {
        try {
            return CompletableFuture.supplyAsync(() -> saveIfNewer(token), writer)
                    .exceptionally(e -> {
                        log.error("Local DB save of {} v{} failed", token.getKey(), token.getVersion(), e);
                        return false;
                    });
        } catch (RejectedExecutionException e) {
            // App is shutting down; the cluster (and the next reload catch-up) still has this version.
            log.warn("Local DB writer stopped, not saving {} v{}", token.getKey(), token.getVersion());
            return CompletableFuture.completedFuture(false);
        }
    }

    private boolean saveIfNewer(Token token) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            TokenEntity row = repository.findById(token.getKey()).orElse(null);
            if (row != null && !isNewer(token, row)) {
                return false; // late or repeated event: we already hold this version or a newer one
            }
            if (row == null) {
                row = new TokenEntity();
                row.setTokenKey(token.getKey());
            }
            row.setStatus(token.getStatus().name());
            row.setVersion(token.getVersion());
            row.setTokenDate(token.getDate());
            row.setPayload(toJson(token));
            row.setSavedAt(Instant.now());
            repository.save(row);
            return true;
        }));
    }

    /** Same rule as TokenOrder (version, then status rank) without parsing the stored JSON. */
    private static boolean isNewer(Token token, TokenEntity row) {
        if (token.getVersion() != row.getVersion()) {
            return token.getVersion() > row.getVersion();
        }
        return token.getStatus().rank() > TokenStatus.valueOf(row.getStatus()).rank();
    }

    public List<Token> findByDate(String date) {
        return repository.findByTokenDate(date).stream().map(row -> fromJson(row.getPayload())).toList();
    }

    public List<TokenEntity> findAll() {
        return repository.findAllByOrderByTokenKeyDesc();
    }

    private String toJson(Token token) {
        try {
            return objectMapper.writeValueAsString(token);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("cannot write token " + token.getKey(), e);
        }
    }

    private Token fromJson(String json) {
        try {
            return objectMapper.readValue(json, Token.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("cannot read stored token", e);
        }
    }

    @PreDestroy
    void flush() throws InterruptedException {
        writer.shutdown();
        if (!writer.awaitTermination(5, TimeUnit.SECONDS)) {
            log.warn("Local DB writer did not finish within 5 s");
        }
    }
}
