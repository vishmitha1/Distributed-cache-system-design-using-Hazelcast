package com.example.tokencluster.cluster;

import com.example.tokencluster.config.HazelcastConfigFactory;
import com.hazelcast.cluster.Member;
import com.hazelcast.cluster.MembershipEvent;
import com.hazelcast.cluster.MembershipListener;
import com.hazelcast.core.LifecycleEvent;
import com.hazelcast.core.LifecycleListener;
import com.hazelcast.partition.MigrationListener;
import com.hazelcast.partition.MigrationState;
import com.hazelcast.partition.ReplicaMigrationEvent;
import com.hazelcast.splitbrainprotection.SplitBrainProtectionEvent;
import com.hazelcast.splitbrainprotection.SplitBrainProtectionListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Logs everything worth seeing while testing: members joining/leaving, partition migrations,
 * split-brain protection going on/off, and the lifecycle (MERGING/MERGED after a split brain).
 * The node name is in every log line through the logging pattern in application.yml.
 */
public class ClusterEventLogger implements MembershipListener, MigrationListener, LifecycleListener,
        SplitBrainProtectionListener {

    private static final Logger log = LoggerFactory.getLogger(ClusterEventLogger.class);

    @Override
    public void memberAdded(MembershipEvent event) {
        log.info("MEMBER ADDED   {} -> cluster size {}", describe(event.getMember()), event.getMembers().size());
    }

    @Override
    public void memberRemoved(MembershipEvent event) {
        log.warn("MEMBER REMOVED {} -> cluster size {}", describe(event.getMember()), event.getMembers().size());
    }

    @Override
    public void migrationStarted(MigrationState state) {
        log.info("MIGRATION STARTED: {} partition replicas planned", state.getPlannedMigrations());
    }

    @Override
    public void migrationFinished(MigrationState state) {
        log.info("MIGRATION FINISHED: {}/{} done in {} ms", state.getCompletedMigrations(),
                state.getPlannedMigrations(), state.getTotalElapsedTime());
    }

    @Override
    public void replicaMigrationCompleted(ReplicaMigrationEvent event) {
        // one event per partition replica: too noisy for INFO
        log.debug("replica migrated: partition {} replica {}", event.getPartitionId(), event.getReplicaIndex());
    }

    @Override
    public void replicaMigrationFailed(ReplicaMigrationEvent event) {
        log.warn("REPLICA MIGRATION FAILED: partition {} replica {}", event.getPartitionId(), event.getReplicaIndex());
    }

    @Override
    public void onChange(SplitBrainProtectionEvent event) {
        if (event.isPresent()) {
            log.info("SPLIT-BRAIN PROTECTION OK: {} members (minimum {}), reads/writes allowed",
                    event.getCurrentMembers().size(), event.getThreshold());
        } else {
            log.error("SPLIT-BRAIN PROTECTION LOST: {} members (minimum {}), reads/writes REFUSED",
                    event.getCurrentMembers().size(), event.getThreshold());
        }
    }

    @Override
    public void stateChanged(LifecycleEvent event) {
        log.info("LIFECYCLE {}", event.getState());
    }

    public static String describe(Member member) {
        return nodeName(member) + " " + member.getAddress() + (member.localMember() ? " (this laptop)" : "");
    }

    public static String nodeName(Member member) {
        String name = member.getAttribute(HazelcastConfigFactory.NODE_NAME_ATTRIBUTE);
        return name == null ? "?" : name;
    }
}
