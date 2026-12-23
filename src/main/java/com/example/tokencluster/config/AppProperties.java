package com.example.tokencluster.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.Name;

import java.util.List;

/**
 * Binds {@code app.*} from application.yml; every value can be overridden with --app.x=y.
 * The defaults repeat application.yml so a missing key never leaves a null.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("LAPTOP-1") String nodeName,
        @DefaultValue Cluster cluster) {

    public record Cluster(
            @DefaultValue("TOKEN-TEST") String name,
            @DefaultValue("5801") int port,
            /* IP pattern of the LAN card, e.g. 192.168.1.*; empty = let Hazelcast pick. */
            @Name("interface") @DefaultValue("192.168.1.*") String networkInterface,
            @DefaultValue("192.168.1.10,192.168.1.11,192.168.1.12") List<String> members,
            @DefaultValue("1") int backupCount,
            /* Split-brain protection minimum cluster size; below 2 the protection is switched off. */
            @DefaultValue("2") int minMembers,
            @DefaultValue("15") int heartbeatTimeoutSeconds) {
    }
}
