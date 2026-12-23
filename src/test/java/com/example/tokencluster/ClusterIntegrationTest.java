package com.example.tokencluster;

import com.example.tokencluster.api.TokenService;
import com.example.tokencluster.api.dto.CreateTokenRequest;
import com.example.tokencluster.config.AppProperties;
import com.example.tokencluster.config.ClusterClock;
import com.example.tokencluster.config.HazelcastConfigFactory;
import com.example.tokencluster.config.TokenMaps;
import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import com.example.tokencluster.processor.LockProcessor;
import com.example.tokencluster.processor.MergeIfNewerProcessor;
import com.hazelcast.cluster.Member;
import com.hazelcast.config.Config;
import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Three real members in one JVM on localhost, built with the production {@link HazelcastConfigFactory}
 * (TCP-IP join, fixed ports, backups, split-brain protection with minimum 2, merge policy).
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ClusterIntegrationTest {

    private static final List<String> MEMBERS = List.of("127.0.0.1:5911", "127.0.0.1:5912", "127.0.0.1:5913");

    private static final List<HazelcastInstance> instances = new ArrayList<>();

    @BeforeAll
    static void startCluster() {
        for (int i = 0; i < 3; i++) {
            AppProperties.Cluster cluster = new AppProperties.Cluster("TOKEN-IT", 5911 + i, "127.0.0.1",
                    MEMBERS, 1, 2, 15);
            Config config = HazelcastConfigFactory.build("IT-" + i, "IT-LAPTOP-" + (i + 1), cluster);
            config.setProperty("hazelcast.wait.seconds.before.join", "1");
            instances.add(Hazelcast.newHazelcastInstance(config));
        }
        for (HazelcastInstance hz : instances) {
            assertThat(hz.getCluster().getMembers()).hasSize(3);
        }
    }

    @AfterAll
    static void stopCluster() {
        instances.forEach(HazelcastInstance::shutdown);
    }

    @BeforeEach
    void clearMaps() {
        tokens(instances.get(0)).clear();
        instances.get(0).getMap(HazelcastConfigFactory.COUNTERS_MAP).clear();
    }

    @Test
    @Order(1)
    void putOnOneMemberIsReadableOnAnother() {
        TokenService serviceA = service(instances.get(0));

        Token created = serviceA.create(request("Nimal"));

        Token onB = tokens(instances.get(1)).get(created.getKey());
        assertThat(onB).isEqualTo(created);
        assertThat(onB.getVersion()).isEqualTo(1);
        assertThat(onB.getCreatedAtNode()).isEqualTo("IT-LAPTOP-1");
    }

    @Test
    @Order(2)
    void createNeverOverwritesAnExistingKey() {
        HazelcastInstance hz = instances.get(0);
        String today = new ClusterClock(hz).today();
        Token squatter = Token.builder().key(today + "-001").tokenNo(1).date(today)
                .status(TokenStatus.PAID).version(4).createRequestId("someone-else").build();
        tokens(hz).put(squatter.getKey(), squatter);

        Token created = service(instances.get(1)).create(request("Kumari")); // counter is still 0

        assertThat(created.getKey()).isEqualTo(today + "-002");
        assertThat(tokens(hz).get(today + "-001")).isEqualTo(squatter);
    }

    @Test
    @Order(3)
    void lockRaceHasExactlyOneWinner() throws Exception {
        Token token = service(instances.get(0)).create(request("Ruwan"));
        int racers = 30;
        ExecutorService pool = Executors.newFixedThreadPool(racers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ProcessorResult>> futures = new ArrayList<>();
        for (int i = 0; i < racers; i++) {
            IMap<String, Token> map = tokens(instances.get(i % 3)); // racers spread over all three members
            LockProcessor lock = new LockProcessor("RACER-" + i, Instant.now());
            futures.add(pool.submit(() -> {
                start.await();
                return map.executeOnKey(token.getKey(), lock);
            }));
        }
        start.countDown();

        long winners = 0;
        for (Future<ProcessorResult> f : futures) {
            if (f.get().ok()) {
                winners++;
            }
        }
        pool.shutdown();

        assertThat(winners).isEqualTo(1);
        Token after = tokens(instances.get(2)).get(token.getKey());
        assertThat(after.getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
        assertThat(after.getVersion()).isEqualTo(2);
    }

    @Test
    @Order(4)
    void mergeIfNewerIgnoresAnOlderCopy() {
        IMap<String, Token> map = tokens(instances.get(0));
        Token token = service(instances.get(0)).create(request("Ayesha"));
        map.executeOnKey(token.getKey(), new LockProcessor("IT-LAPTOP-2", Instant.now())); // now v2 IN_PAYMENT

        ProcessorResult stale = tokens(instances.get(1)).executeOnKey(token.getKey(), new MergeIfNewerProcessor(token));

        assertThat(stale.changed()).isFalse();
        Token now = map.get(token.getKey());
        assertThat(now.getVersion()).isEqualTo(2);
        assertThat(now.getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);

        Token newer = now.toBuilder().status(TokenStatus.PAID).invoiceNo("INV-X").version(3).build();
        ProcessorResult applied = tokens(instances.get(2)).executeOnKey(token.getKey(), new MergeIfNewerProcessor(newer));

        assertThat(applied.changed()).isTrue();
        assertThat(map.get(token.getKey()).getVersion()).isEqualTo(3);
    }

    @Test
    @Order(99) // kills a member: must run last
    void killingTheOwnerKeepsTheTokenWithTheSameVersion() {
        HazelcastInstance any = instances.get(0);
        Token token = service(any).create(request("Dilshan"));
        tokens(any).executeOnKey(token.getKey(), new LockProcessor("IT-LAPTOP-1", Instant.now())); // v2

        Member owner = any.getPartitionService().getPartition(token.getKey()).getOwner();
        HazelcastInstance ownerInstance = instances.stream()
                .filter(hz -> hz.getCluster().getLocalMember().equals(owner))
                .findFirst().orElseThrow();
        HazelcastInstance survivor = instances.stream().filter(hz -> hz != ownerInstance).findFirst().orElseThrow();

        ownerInstance.getLifecycleService().terminate(); // like killing the process: no graceful hand-over
        instances.remove(ownerInstance);

        Token after = tokens(survivor).get(token.getKey());
        assertThat(after).isNotNull();
        assertThat(after.getVersion()).isEqualTo(2);
        assertThat(after.getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
        assertThat(after.getLockedByNode()).isEqualTo("IT-LAPTOP-1");
    }

    private static IMap<String, Token> tokens(HazelcastInstance hz) {
        return hz.getMap(HazelcastConfigFactory.TOKENS_MAP);
    }

    private static TokenService service(HazelcastInstance hz) {
        String node = hz.getCluster().getLocalMember().getAttribute(HazelcastConfigFactory.NODE_NAME_ATTRIBUTE);
        return new TokenService(hz, new TokenMaps(hz), new ClusterClock(hz), hz.getFlakeIdGenerator("invoice-ids"),
                new AppProperties(node, null));
    }

    private static CreateTokenRequest request(String customer) {
        return new CreateTokenRequest(customer, null,
                List.of(new CreateTokenRequest.Line("Paracetamol 500mg", 2, new BigDecimal("5.00"))));
    }
}
