package com.example.tokencluster.cluster;

import com.example.tokencluster.config.HazelcastConfigFactory;
import com.hazelcast.cluster.Member;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.core.HazelcastInstanceAware;
import com.hazelcast.map.LocalMapStats;

import java.io.Serializable;
import java.util.concurrent.Callable;

/**
 * Runs on EVERY member (IExecutorService.submitToAllMembers) and reports that member's local
 * share of the {@code tokens} map. Local stats only exist on the member itself, which is why it
 * has to be executed there. No Spring: Hazelcast injects its own instance on the target member.
 */
public class MapStatsCallable implements Callable<MemberMapStats>, Serializable, HazelcastInstanceAware {

    private static final long serialVersionUID = 1L;

    private transient HazelcastInstance hz;

    @Override
    public void setHazelcastInstance(HazelcastInstance hazelcastInstance) {
        this.hz = hazelcastInstance;
    }

    @Override
    public MemberMapStats call() {
        Member me = hz.getCluster().getLocalMember();
        String nodeName = me.getAttribute(HazelcastConfigFactory.NODE_NAME_ATTRIBUTE);
        if (!MinMembersCheck.present(hz)) {
            // Below min-members the map may not be openable yet (see TokenMaps): report "unknown".
            return new MemberMapStats(me.getUuid().toString(), me.getAddress().toString(), nodeName, -1, -1, -1);
        }
        LocalMapStats stats = hz.getMap(HazelcastConfigFactory.TOKENS_MAP).getLocalMapStats();
        return new MemberMapStats(me.getUuid().toString(), me.getAddress().toString(), nodeName,
                stats.getOwnedEntryCount(), stats.getBackupEntryCount(), stats.getHeapCost());
    }
}
