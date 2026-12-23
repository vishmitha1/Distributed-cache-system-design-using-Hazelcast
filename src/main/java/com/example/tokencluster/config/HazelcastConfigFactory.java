package com.example.tokencluster.config;

import com.example.tokencluster.cluster.ClusterEventLogger;
import com.example.tokencluster.cluster.HigherCounterMergePolicy;
import com.example.tokencluster.cluster.HigherVersionMergePolicy;
import com.hazelcast.config.Config;
import com.hazelcast.config.IndexConfig;
import com.hazelcast.config.IndexType;
import com.hazelcast.config.JoinConfig;
import com.hazelcast.config.ListenerConfig;
import com.hazelcast.config.MapConfig;
import com.hazelcast.config.MergePolicyConfig;
import com.hazelcast.config.NetworkConfig;
import com.hazelcast.config.SplitBrainProtectionConfig;
import com.hazelcast.config.SplitBrainProtectionListenerConfig;
import com.hazelcast.splitbrainprotection.SplitBrainProtectionOn;

import java.util.List;

/**
 * Builds the member {@link Config} from {@code app.cluster.*}. Plain static code (no Spring) so the
 * integration test can start several members in one JVM with exactly the production settings.
 */
public final class HazelcastConfigFactory {

    public static final String TOKENS_MAP = "tokens";
    public static final String COUNTERS_MAP = "token-counters";
    public static final String SPLIT_BRAIN_PROTECTION = "min-members";
    public static final String NODE_NAME_ATTRIBUTE = "node-name";

    private HazelcastConfigFactory() {
    }

    public static Config build(String instanceName, String nodeName, AppProperties.Cluster cluster) {
        Config config = new Config();
        config.setInstanceName(instanceName);
        config.setClusterName(cluster.name());
        // Entry processors and tokens arrive from other laptops; inside the Spring Boot fat jar they
        // must be loaded with the application class loader, not the JVM system one.
        config.setClassLoader(HazelcastConfigFactory.class.getClassLoader());
        // Lets every member (and the web page) show laptop names instead of only IP addresses.
        config.getMemberAttributeConfig().setAttribute(NODE_NAME_ATTRIBUTE, nodeName);

        config.setProperty("hazelcast.shutdownhook.policy", "GRACEFUL");
        config.setProperty("hazelcast.max.no.heartbeat.seconds", String.valueOf(cluster.heartbeatTimeoutSeconds()));
        config.setProperty("hazelcast.phone.home.enabled", "false");
        config.setProperty("hazelcast.logging.type", "slf4j");
        // How soon a healed split brain is noticed and merged. Defaults are 300 s / 100 s; shorter
        // makes the cable-pull test practical, and costs only a cheap periodic member search.
        config.setProperty("hazelcast.merge.first.run.delay.seconds", "30");
        config.setProperty("hazelcast.merge.next.run.delay.seconds", "30");

        configureNetwork(config, cluster);

        boolean protect = cluster.minMembers() >= 2;
        if (protect) {
            // Hazelcast does not accept a minimum below 2; with 1 (single laptop demo) we switch it off.
            config.addSplitBrainProtectionConfig(new SplitBrainProtectionConfig(SPLIT_BRAIN_PROTECTION, true, cluster.minMembers())
                    .setProtectOn(SplitBrainProtectionOn.READ_WRITE)
                    .addListenerConfig(new SplitBrainProtectionListenerConfig(new ClusterEventLogger())));
        }

        config.addMapConfig(tokensMap(cluster, protect));
        config.addMapConfig(countersMap(cluster, protect));
        config.addListenerConfig(new ListenerConfig(new ClusterEventLogger()));
        return config;
    }

    private static void configureNetwork(Config config, AppProperties.Cluster cluster) {
        NetworkConfig network = config.getNetworkConfig();
        // A fixed port on every laptop: the member list and the firewall rule only need one port.
        network.setPort(cluster.port()).setPortAutoIncrement(false);
        if (hasText(cluster.networkInterface())) {
            network.getInterfaces().setEnabled(true).addInterface(cluster.networkInterface());
            // Listen only on the LAN card (not Wi-Fi, VPN or Docker adapters).
            config.setProperty("hazelcast.socket.bind.any", "false");
        }
        JoinConfig join = network.getJoin();
        join.getMulticastConfig().setEnabled(false);
        join.getAutoDetectionConfig().setEnabled(false);
        join.getTcpIpConfig().setEnabled(true).setMembers(withPort(cluster.members(), cluster.port()));
    }

    private static MapConfig tokensMap(AppProperties.Cluster cluster, boolean protect) {
        MapConfig map = new MapConfig(TOKENS_MAP)
                .setBackupCount(cluster.backupCount())
                .setAsyncBackupCount(0)
                .setMergePolicyConfig(new MergePolicyConfig(HigherVersionMergePolicy.class.getName(),
                        MergePolicyConfig.DEFAULT_BATCH_SIZE));
        map.addIndexConfig(new IndexConfig(IndexType.HASH, "status"));
        map.addIndexConfig(new IndexConfig(IndexType.HASH, "invoiceNo"));
        if (protect) {
            map.setSplitBrainProtectionName(SPLIT_BRAIN_PROTECTION);
        }
        return map;
    }

    private static MapConfig countersMap(AppProperties.Cluster cluster, boolean protect) {
        MapConfig map = new MapConfig(COUNTERS_MAP)
                .setBackupCount(cluster.backupCount())
                .setAsyncBackupCount(0)
                .setMergePolicyConfig(new MergePolicyConfig(HigherCounterMergePolicy.class.getName(),
                        MergePolicyConfig.DEFAULT_BATCH_SIZE));
        if (protect) {
            map.setSplitBrainProtectionName(SPLIT_BRAIN_PROTECTION);
        }
        return map;
    }

    /** "192.168.1.10" → "192.168.1.10:5801", so Hazelcast never probes its default port range. */
    private static List<String> withPort(List<String> members, int port) {
        if (members == null) {
            return List.of();
        }
        return members.stream()
                .map(String::trim)
                .filter(m -> !m.isEmpty())
                .map(m -> m.contains(":") ? m : m + ":" + port)
                .toList();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
