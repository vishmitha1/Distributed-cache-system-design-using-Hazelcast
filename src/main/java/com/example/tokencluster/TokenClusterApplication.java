package com.example.tokencluster;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.hazelcast.HazelcastAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Hazelcast auto-configuration is excluded: {@code HazelcastSetup} creates the one member of this
 * laptop from {@code app.cluster.*}, and nothing else may start a second one.
 */
@SpringBootApplication(exclude = HazelcastAutoConfiguration.class)
@ConfigurationPropertiesScan
public class TokenClusterApplication {

    public static void main(String[] args) {
        SpringApplication.run(TokenClusterApplication.class, args);
    }
}
