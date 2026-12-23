package com.example.tokencluster.cluster;

import com.example.tokencluster.config.HazelcastConfigFactory;
import com.hazelcast.core.HazelcastInstance;

/** Is the split-brain protection currently letting reads and writes through? */
public final class MinMembersCheck {

    private MinMembersCheck() {
    }

    public static boolean enabled(HazelcastInstance hz) {
        // containsKey, not getSplitBrainProtectionConfig(name): that getter creates a default config when missing.
        return hz.getConfig().getSplitBrainProtectionConfigs().containsKey(HazelcastConfigFactory.SPLIT_BRAIN_PROTECTION);
    }

    public static boolean present(HazelcastInstance hz) {
        return !enabled(hz) || hz.getSplitBrainProtectionService()
                .getSplitBrainProtection(HazelcastConfigFactory.SPLIT_BRAIN_PROTECTION)
                .hasMinimumSize();
    }
}
