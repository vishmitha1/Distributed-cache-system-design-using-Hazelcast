package com.example.tokencluster.config;

import com.hazelcast.core.HazelcastInstance;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Time as the cluster sees it. Laptop clocks drift; the token number of the day and all
 * timestamps use Hazelcast's cluster time so two laptops never disagree on "today".
 */
@Component
public class ClusterClock {

    public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final HazelcastInstance hz;

    public ClusterClock(HazelcastInstance hz) {
        this.hz = hz;
    }

    public Instant now() {
        return Instant.ofEpochMilli(hz.getCluster().getClusterTime());
    }

    /** Today's date (yyyyMMdd) from cluster time; also the key prefix of today's tokens. */
    public String today() {
        return LocalDate.ofInstant(now(), ZoneId.systemDefault()).format(DAY);
    }

    /** Cluster time minus this laptop's clock, in milliseconds. */
    public long offsetMillis() {
        return hz.getCluster().getClusterTime() - System.currentTimeMillis();
    }
}
