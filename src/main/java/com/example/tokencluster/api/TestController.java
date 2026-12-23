package com.example.tokencluster.api;

import com.example.tokencluster.api.dto.CreateTokenRequest;
import com.example.tokencluster.api.dto.RaceResult;
import com.example.tokencluster.model.Token;
import com.hazelcast.core.HazelcastInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Helpers for the test scenarios in the README. */
@RestController
@RequestMapping("/api/test")
public class TestController {

    private static final Logger log = LoggerFactory.getLogger(TestController.class);
    private static final long SAFE_WAIT_MILLIS = 60_000;

    private static final String[] CUSTOMERS = {"Nimal Perera", "Kumari Silva", "Ruwan Fernando", "Ayesha Khan",
            "Dilshan Jayasuriya", "Sanduni Wijesinghe", "Mohamed Rizwan", "Tharushi Gamage"};
    private static final Map<String, String> ITEMS = Map.of(
            "Paracetamol 500mg", "5.00", "Amoxicillin 250mg", "18.50", "Vitamin C 1000mg", "12.00",
            "Cetirizine 10mg", "7.25", "ORS sachet", "35.00", "Omeprazole 20mg", "22.40");

    private final TokenService tokenService;
    private final HazelcastInstance hz;
    private final ConfigurableApplicationContext context;

    public TestController(TokenService tokenService, HazelcastInstance hz, ConfigurableApplicationContext context) {
        this.tokenService = tokenService;
        this.hz = hz;
        this.context = context;
    }

    @PostMapping("/race/{key}")
    public RaceResult race(@PathVariable String key, @RequestParam(defaultValue = "10") int racers) {
        if (racers < 2 || racers > 100) {
            throw new IllegalArgumentException("racers must be between 2 and 100");
        }
        return tokenService.race(key, racers);
    }

    @PostMapping("/seed")
    public List<String> seed(@RequestParam(defaultValue = "20") int count) {
        if (count < 1 || count > 500) {
            throw new IllegalArgumentException("count must be between 1 and 500");
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<String> items = new ArrayList<>(ITEMS.keySet());
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            List<CreateTokenRequest.Line> lines = new ArrayList<>();
            int lineCount = random.nextInt(1, 4);
            for (int l = 0; l < lineCount; l++) {
                String item = items.get(random.nextInt(items.size()));
                lines.add(new CreateTokenRequest.Line(item, random.nextInt(1, 6), new BigDecimal(ITEMS.get(item))));
            }
            Token token = tokenService.create(new CreateTokenRequest(CUSTOMERS[random.nextInt(CUSTOMERS.length)], null, lines));
            keys.add(token.getKey());
        }
        return keys;
    }

    /**
     * Waits until every partition has an up-to-date backup on another member, then shuts this
     * member down gracefully (it hands its partitions over before leaving), then stops the app.
     */
    @PostMapping("/shutdown-safe")
    public Map<String, Object> shutdownSafe() throws InterruptedException {
        long deadline = System.currentTimeMillis() + SAFE_WAIT_MILLIS;
        while (!hz.getPartitionService().isClusterSafe()) {
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("cluster still not safe after " + SAFE_WAIT_MILLIS / 1000
                        + " s (migrations running?), not shutting down");
            }
            Thread.sleep(500);
        }
        int members = hz.getCluster().getMembers().size();
        log.warn("SAFE SHUTDOWN requested: cluster is safe, {} members, shutting down this member", members);
        Thread stopper = new Thread(() -> {
            sleepQuietly();
            hz.shutdown(); // graceful: partitions migrate away before the member leaves
            System.exit(SpringApplication.exit(context, () -> 0));
        }, "safe-shutdown");
        stopper.start();
        return Map.of("message", "cluster is safe, shutting down this laptop's member and app",
                "lastMember", members == 1);
    }

    /** Lets the HTTP response leave before the web server stops. */
    private static void sleepQuietly() {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
