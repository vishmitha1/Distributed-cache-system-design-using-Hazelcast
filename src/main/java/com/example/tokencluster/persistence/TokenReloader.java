package com.example.tokencluster.persistence;

import com.example.tokencluster.cluster.MinMembersCheck;
import com.example.tokencluster.config.ClusterClock;
import com.example.tokencluster.config.TokenMaps;
import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.processor.MergeIfNewerProcessor;
import com.example.tokencluster.processor.SetIfHigherProcessor;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.core.LifecycleEvent;
import com.hazelcast.map.IMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * On startup, publishes today's tokens from this laptop's H2 copy back into the cluster, restores
 * the day counter, and then brings the H2 copy up to date from the cluster.
 * <p>
 * This is what makes "all laptops restarted" survivable without Hazelcast Enterprise Persistence:
 * every laptop holds a full copy, every laptop publishes it, and {@link MergeIfNewerProcessor}
 * keeps only the newest version of each token, whatever order the laptops start in.
 */
@Component
public class TokenReloader {

    private static final Logger log = LoggerFactory.getLogger(TokenReloader.class);
    private static final long RETRY_MILLIS = 2_000;

    private final HazelcastInstance hz;
    private final TokenMaps maps;
    private final LocalTokenStore store;
    private final TokenEventListener listener;
    private final ClusterClock clock;

    private volatile ReloadSummary lastSummary;

    public TokenReloader(HazelcastInstance hz, TokenMaps maps, LocalTokenStore store,
                         TokenEventListener listener, ClusterClock clock) {
        this.hz = hz;
        this.maps = maps;
        this.store = store;
        this.listener = listener;
        this.clock = clock;
    }

    public ReloadSummary lastSummary() {
        return lastSummary;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        // Own thread: the first laptop may have to wait minutes for the second one (min-members),
        // and the web page should already work while it waits.
        startDaemon(this::reloadWhenPossible, "token-reloader");
        hz.getLifecycleService().addLifecycleListener(event -> {
            if (event.getState() == LifecycleEvent.LifecycleState.MERGED) {
                startDaemon(this::catchUpAfterMerge, "token-merge-catchup");
            }
        });
    }

    /**
     * After a split brain heals, the tokens changed on the other side reach this member by
     * partition migration, which fires no entry events. Pull them into H2 explicitly, and
     * re-register the listener in case the old registration did not survive the merge.
     */
    private void catchUpAfterMerge() {
        while (hz.getLifecycleService().isRunning()) {
            try {
                listener.reRegister();
                int caughtUp = catchUpLocalCopy(maps.tokens());
                log.info("AFTER SPLIT-BRAIN MERGE: listener re-registered, local DB caught up {} tokens from the cluster",
                        caughtUp);
                return;
            } catch (RuntimeException e) {
                log.warn("AFTER SPLIT-BRAIN MERGE: catch-up failed ({}), retrying", e.toString());
                sleep();
            }
        }
    }

    private static void startDaemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private void reloadWhenPossible() {
        boolean announced = false;
        while (hz.getLifecycleService().isRunning()) {
            if (!MinMembersCheck.present(hz)) {
                if (!announced) {
                    log.info("RELOAD waiting: cluster is below the minimum member count, map is read/write protected");
                    announced = true;
                }
                sleep();
                continue;
            }
            try {
                // Listener first, so changes made while the reload runs reach H2 too.
                listener.registerOnce();
                lastSummary = reload();
                return;
            } catch (RuntimeException e) {
                // e.g. a member left mid reload: MergeIfNewer is safe to repeat, so just run it again.
                log.warn("RELOAD failed ({}), retrying", e.toString());
                sleep();
            }
        }
    }

    ReloadSummary reload() {
        IMap<String, Token> tokens = maps.tokens();
        String today = clock.today();
        List<Token> local = store.findByDate(today);
        int applied = 0;
        int stale = 0;
        int conflicts = 0;
        long highestNo = 0;
        for (Token token : local) {
            highestNo = Math.max(highestNo, token.getTokenNo());
            ProcessorResult result = tokens.executeOnKey(token.getKey(), new MergeIfNewerProcessor(token));
            if (!result.ok()) {
                conflicts++;
                log.warn("RELOAD conflict {}: {}", token.getKey(), result.message());
            } else if (result.changed()) {
                applied++;
            } else {
                stale++;
            }
        }
        // Never lower the counter: other laptops may already have created tokens today.
        long counterAfter = maps.counters().executeOnKey(today, new SetIfHigherProcessor(highestNo));

        int caughtUp = catchUpLocalCopy(tokens);

        ReloadSummary summary = new ReloadSummary(today, local.size(), applied, stale, conflicts,
                counterAfter, caughtUp, clock.now());
        log.info("RELOAD {}: loaded {} tokens from local DB, applied {} newer, ignored {} stale, {} conflicts; "
                        + "counter[{}]={}; local DB caught up {} tokens from the cluster",
                today, summary.loaded(), applied, stale, conflicts, today, counterAfter, caughtUp);
        return summary;
    }

    /**
     * A laptop that was off missed the entry events of that time. Pull every cluster token through
     * the same version check so its H2 copy catches up (the listener only sees future changes).
     */
    private int catchUpLocalCopy(IMap<String, Token> tokens) {
        List<CompletableFuture<Boolean>> saves = new ArrayList<>();
        for (Token token : tokens.values()) {
            saves.add(store.saveIfNewerAsync(token));
        }
        return (int) saves.stream().filter(CompletableFuture::join).count();
    }

    private static void sleep() {
        try {
            Thread.sleep(RETRY_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
