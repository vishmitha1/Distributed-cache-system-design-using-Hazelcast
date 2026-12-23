package com.example.tokencluster.config;

import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.flakeidgen.FlakeIdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one and only Hazelcast member of this laptop. Spring Boot's Hazelcast auto-configuration is
 * excluded in {@code TokenClusterApplication}, so nothing else can start a second instance.
 * The maps are not beans: see {@link TokenMaps} for why they are fetched on use.
 */
@Configuration
public class HazelcastSetup {

    public static final String INSTANCE_NAME = "TOKEN-TEST";

    @Bean(destroyMethod = "shutdown")
    public HazelcastInstance hazelcastInstance(AppProperties props) {
        // Blocks until this member has joined the cluster (or decided it is the first one).
        return Hazelcast.newHazelcastInstance(HazelcastConfigFactory.build(INSTANCE_NAME, props.nodeName(), props.cluster()));
    }

    /** Cluster-unique ids for generated invoice numbers; survives restarts without storing state. */
    @Bean
    public FlakeIdGenerator invoiceIds(HazelcastInstance hz) {
        return hz.getFlakeIdGenerator("invoice-ids");
    }
}
