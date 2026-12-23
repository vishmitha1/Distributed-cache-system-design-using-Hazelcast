package com.example.tokencluster.persistence;

import com.example.tokencluster.config.TokenMaps;
import com.example.tokencluster.model.Token;
import com.hazelcast.core.EntryEvent;
import com.hazelcast.map.listener.EntryAddedListener;
import com.hazelcast.map.listener.EntryMergedListener;
import com.hazelcast.map.listener.EntryUpdatedListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Keeps this laptop's H2 copy in step with the cluster.
 * <p>
 * Registered with {@code addEntryListener(this, true)} (not a local listener): each laptop gets
 * the events for ALL tokens, not only the ones it owns, so every H2 file holds the full set.
 * The save itself is handed to {@link LocalTokenStore}'s writer thread; blocking the Hazelcast
 * event thread on disk I/O would delay events for every other key on that thread.
 * <p>
 * Registration waits for {@link TokenReloader}: the map cannot be opened while this laptop is
 * below min-members (see TokenMaps). Events missed before that are covered by the reload catch-up.
 */
@Component
public class TokenEventListener implements EntryAddedListener<String, Token>, EntryUpdatedListener<String, Token>,
        EntryMergedListener<String, Token> {

    private final TokenMaps maps;
    private final LocalTokenStore store;
    private volatile UUID registrationId;

    public TokenEventListener(TokenMaps maps, LocalTokenStore store) {
        this.maps = maps;
        this.store = store;
    }

    /** Called by the reloader thread only; safe to call again after a failed reload attempt. */
    synchronized void registerOnce() {
        if (registrationId == null) {
            registrationId = maps.tokens().addEntryListener(this, true);
        }
    }

    /**
     * After a split brain heals this member has re-joined as a new member, and its old
     * registration may be gone. Drop it (if it still exists) and register again, so events are
     * neither lost nor delivered twice.
     */
    synchronized void reRegister() {
        if (registrationId != null) {
            try {
                maps.tokens().removeEntryListener(registrationId);
            } catch (RuntimeException e) {
                // already gone with the old cluster: nothing to remove
            }
            registrationId = null;
        }
        registerOnce();
    }

    @Override
    public void entryAdded(EntryEvent<String, Token> event) {
        store.saveIfNewerAsync(event.getValue());
    }

    @Override
    public void entryUpdated(EntryEvent<String, Token> event) {
        store.saveIfNewerAsync(event.getValue());
    }

    @Override
    public void entryMerged(EntryEvent<String, Token> event) {
        store.saveIfNewerAsync(event.getValue());
    }
}
