package com.example.tokencluster.config;

import com.example.tokencluster.cluster.MinMembersCheck;
import com.example.tokencluster.model.Token;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;
import com.hazelcast.splitbrainprotection.SplitBrainProtectionException;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Access to the two maps, fetched on use instead of held as beans.
 * <p>
 * Why: the first proxy of a map builds its indexes, which Hazelcast treats as a write. While the
 * first laptop is alone (below min-members) that write is refused, so creating the maps at startup
 * would stop the app. Fetched lazily, a call below the minimum just fails with a
 * SplitBrainProtectionException (shown as 503), and works once the next laptop joins.
 * {@code getMap} is cheap after the first success: Hazelcast caches the proxy.
 */
@Component
public class TokenMaps {

    private final HazelcastInstance hz;
    private final Set<String> opened = ConcurrentHashMap.newKeySet();

    public TokenMaps(HazelcastInstance hz) {
        this.hz = hz;
    }

    public IMap<String, Token> tokens() {
        return open(HazelcastConfigFactory.TOKENS_MAP);
    }

    public IMap<String, Long> counters() {
        return open(HazelcastConfigFactory.COUNTERS_MAP);
    }

    private <V> IMap<String, V> open(String name) {
        // Refuse up front instead of letting Hazelcast try: a failed first open logs a full stack
        // trace, and the web page polls every 2 s.
        if (!opened.contains(name) && !MinMembersCheck.present(hz)) {
            throw new SplitBrainProtectionException("cluster below minimum members, map " + name + " not opened yet");
        }
        IMap<String, V> map = hz.getMap(name);
        opened.add(name);
        return map;
    }
}
