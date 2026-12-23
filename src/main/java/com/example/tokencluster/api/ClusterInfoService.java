package com.example.tokencluster.api;

import com.example.tokencluster.api.dto.ClusterInfo;
import com.example.tokencluster.cluster.ClusterEventLogger;
import com.example.tokencluster.cluster.MapStatsCallable;
import com.example.tokencluster.cluster.MemberMapStats;
import com.example.tokencluster.cluster.MinMembersCheck;
import com.example.tokencluster.config.AppProperties;
import com.example.tokencluster.persistence.TokenReloader;
import com.hazelcast.cluster.Member;
import com.hazelcast.core.HazelcastInstance;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class ClusterInfoService {

    private static final long CLOCK_WARNING_MILLIS = 60_000;

    private final HazelcastInstance hz;
    private final TokenReloader reloader;
    private final AppProperties props;

    public ClusterInfoService(HazelcastInstance hz, TokenReloader reloader, AppProperties props) {
        this.hz = hz;
        this.reloader = reloader;
        this.props = props;
    }

    public ClusterInfo info() {
        List<Member> members = new ArrayList<>(hz.getCluster().getMembers());
        // The member set is ordered by join time; the first (oldest) member is the coordinator (master).
        Member oldest = members.isEmpty() ? null : members.get(0);
        List<ClusterInfo.MemberInfo> memberInfos = members.stream()
                .map(m -> new ClusterInfo.MemberInfo(m.getAddress().toString(), m.getUuid().toString(),
                        ClusterEventLogger.nodeName(m), m.localMember(), m.equals(oldest)))
                .toList();

        long localTime = System.currentTimeMillis();
        long clusterTime = hz.getCluster().getClusterTime();
        long offset = clusterTime - localTime;
        String clockWarning = Math.abs(offset) > CLOCK_WARNING_MILLIS
                ? "this laptop's clock is " + Math.abs(offset) / 1000 + " s " + (offset > 0 ? "behind" : "ahead of")
                + " the cluster; fix the Windows time" : null;

        return new ClusterInfo(props.nodeName(), props.cluster().name(),
                hz.getCluster().getClusterState().name(), members.size(),
                oldest == null ? null : ClusterEventLogger.describe(oldest),
                hz.getPartitionService().isClusterSafe(),
                MinMembersCheck.enabled(hz), props.cluster().minMembers(), MinMembersCheck.present(hz),
                clusterTime, localTime, offset, clockWarning, memberInfos, reloader.lastSummary());
    }

    /** Asks every member for its local share of the tokens map; a slow or dying member gives an empty row. */
    public List<MemberMapStats> stats() {
        Map<Member, Future<MemberMapStats>> futures = hz.getExecutorService("stats")
                .submitToAllMembers(new MapStatsCallable());
        List<MemberMapStats> result = new ArrayList<>();
        for (Member member : hz.getCluster().getMembers()) {
            result.add(await(futures.get(member), member));
        }
        return result;
    }

    private static MemberMapStats await(Future<MemberMapStats> future, Member member) {
        if (future != null) { // null when the member joined after the tasks were sent
            try {
                return future.get(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException | TimeoutException e) {
                // member is leaving or busy: show it without numbers
            }
        }
        return new MemberMapStats(member.getUuid().toString(), member.getAddress().toString(),
                ClusterEventLogger.nodeName(member), -1, -1, -1);
    }

}
