package com.example.tokencluster.api;

import com.example.tokencluster.api.dto.CreateTokenRequest;
import com.example.tokencluster.api.dto.PayRequest;
import com.example.tokencluster.api.dto.RaceResult;
import com.example.tokencluster.api.dto.TokenRow;
import com.example.tokencluster.cluster.ClusterEventLogger;
import com.example.tokencluster.config.AppProperties;
import com.example.tokencluster.config.ClusterClock;
import com.example.tokencluster.config.TokenMaps;
import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenLine;
import com.example.tokencluster.model.TokenStatus;
import com.example.tokencluster.processor.LockProcessor;
import com.example.tokencluster.processor.MarkIssuedProcessor;
import com.example.tokencluster.processor.MarkPaidProcessor;
import com.example.tokencluster.processor.NextNumberProcessor;
import com.example.tokencluster.processor.ReleaseProcessor;
import com.example.tokencluster.processor.VoidProcessor;
import com.hazelcast.cluster.Member;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.flakeidgen.FlakeIdGenerator;
import com.hazelcast.map.EntryProcessor;
import com.hazelcast.map.IMap;
import com.hazelcast.partition.Partition;
import com.hazelcast.query.Predicates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final int MAX_NUMBER_ATTEMPTS = 50;

    private final HazelcastInstance hz;
    private final TokenMaps maps;
    private final ClusterClock clock;
    private final FlakeIdGenerator invoiceIds;
    private final String node;

    public TokenService(HazelcastInstance hz, TokenMaps maps, ClusterClock clock, FlakeIdGenerator invoiceIds,
                        AppProperties props) {
        this.hz = hz;
        this.maps = maps;
        this.clock = clock;
        this.invoiceIds = invoiceIds;
        this.node = props.nodeName();
    }

    /** Fetched per call, see {@link TokenMaps}: below min-members this throws and the API answers 503. */
    private IMap<String, Token> tokens() {
        return maps.tokens();
    }

    private IMap<String, Long> counters() {
        return maps.counters();
    }

    public Token create(CreateTokenRequest request) {
        List<TokenLine> lines = toLines(request);
        BigDecimal billTotal = lines.stream().map(TokenLine::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        String today = clock.today();
        Instant now = clock.now();
        String requestId = UUID.randomUUID().toString();

        for (int attempt = 0; attempt < MAX_NUMBER_ATTEMPTS; attempt++) {
            long number = counters().executeOnKey(today, new NextNumberProcessor());
            String key = today + "-" + String.format("%03d", number);
            Token token = Token.builder()
                    .key(key).tokenNo((int) number).date(today)
                    .status(TokenStatus.WAITING_PAYMENT).version(1)
                    .customerName(request.customerName().trim()).lines(lines).billTotal(billTotal)
                    .createdBy(hasText(request.createdBy()) ? request.createdBy() : node)
                    .createdAtNode(node).createdAt(now).createRequestId(requestId)
                    .lastChangedByNode(node).lastChangedAt(now)
                    .build();
            // putIfAbsent, never put: a key that already exists (counter restored too low after a
            // restart) must not be overwritten. If Hazelcast retried our own putIfAbsent after a
            // member died, the "existing" value is our own token: same request id, so it is a success.
            Token existing = tokens().putIfAbsent(key, token);
            if (existing == null || requestId.equals(existing.getCreateRequestId())) {
                return token;
            }
            log.warn("Token key {} is already used, taking the next number", key);
        }
        throw new IllegalStateException("no free token number after " + MAX_NUMBER_ATTEMPTS + " attempts");
    }

    public ProcessorResult lock(String key) {
        return run(key, new LockProcessor(node, clock.now()));
    }

    public ProcessorResult release(String key, boolean force) {
        return run(key, new ReleaseProcessor(node, force, clock.now()));
    }

    public ProcessorResult pay(String key, PayRequest request) {
        String invoiceNo = request != null && hasText(request.invoiceNo())
                ? request.invoiceNo().trim()
                : "INV-" + node + "-" + invoiceIds.newId();
        BigDecimal paidTotal = request == null ? null : request.paidTotal();
        return run(key, new MarkPaidProcessor(node, invoiceNo, paidTotal, clock.now()));
    }

    public ProcessorResult issue(String key) {
        return run(key, new MarkIssuedProcessor(node, clock.now()));
    }

    public ProcessorResult voidToken(String key) {
        return run(key, new VoidProcessor(node, clock.now()));
    }

    public List<TokenRow> list(TokenStatus status) {
        Collection<Token> values = status == null ? tokens().values() : tokens().values(Predicates.equal("status", status));
        return values.stream()
                .sorted(Comparator.comparing(Token::getKey).reversed())
                .map(this::toRow)
                .toList();
    }

    public TokenRow get(String key) {
        Token token = tokens().get(key);
        if (token == null) {
            throw new TokenNotFoundException(key);
        }
        return toRow(token);
    }

    /**
     * Fires {@code racers} LockProcessors at the same token at the same moment, each pretending
     * to be a different laptop. The owner runs them one after another, so exactly one can win.
     */
    public RaceResult race(String key, int racers) {
        Token token = get(key).token();
        if (token.getStatus() != TokenStatus.WAITING_PAYMENT) {
            throw new TokenRefusedException("race needs a WAITING_PAYMENT token (token is " + token.getStatus() + ")", token);
        }
        ExecutorService pool = Executors.newFixedThreadPool(racers);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<ProcessorResult>> futures = new ArrayList<>();
            for (int i = 1; i <= racers; i++) {
                LockProcessor racer = new LockProcessor("RACE-" + i, clock.now());
                futures.add(pool.submit(() -> {
                    start.await();
                    return tokens().executeOnKey(key, racer);
                }));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            long succeeded = 0;
            String winner = null;
            for (int i = 0; i < futures.size(); i++) {
                ProcessorResult result = futures.get(i).get();
                results.add("RACE-" + (i + 1) + ": " + (result.ok() ? "OK " : "REFUSED ") + result.message());
                if (result.ok()) {
                    succeeded++;
                    winner = "RACE-" + (i + 1);
                }
            }
            log.info("RACE on {}: {} racers, {} succeeded (winner {})", key, racers, succeeded, winner);
            return new RaceResult(key, racers, succeeded, winner, results);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("race interrupted", e);
        } catch (Exception e) {
            throw new IllegalStateException("race failed: " + e.getMessage(), e);
        } finally {
            pool.shutdownNow();
        }
    }

    private ProcessorResult run(String key, EntryProcessor<String, Token, ProcessorResult> processor) {
        ProcessorResult result = tokens().executeOnKey(key, processor);
        if (!result.ok()) {
            if (result.token() == null) {
                throw new TokenNotFoundException(key);
            }
            throw new TokenRefusedException(result.message(), result.token());
        }
        return result;
    }

    private TokenRow toRow(Token token) {
        Partition partition = hz.getPartitionService().getPartition(token.getKey());
        Member owner = partition.getOwner(); // null for a moment while a partition migrates
        return new TokenRow(token, partition.getPartitionId(),
                owner == null ? null : owner.getAddress().toString(),
                owner == null ? null : ClusterEventLogger.nodeName(owner));
    }

    private static List<TokenLine> toLines(CreateTokenRequest request) {
        if (request == null || !hasText(request.customerName())) {
            throw new IllegalArgumentException("customerName is required");
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("at least one line is required");
        }
        return request.lines().stream().map(line -> {
            if (!hasText(line.itemName()) || line.qty() <= 0 || line.unitPrice() == null
                    || line.unitPrice().signum() < 0) {
                throw new IllegalArgumentException("each line needs itemName, qty > 0 and unitPrice >= 0");
            }
            BigDecimal total = line.unitPrice().multiply(BigDecimal.valueOf(line.qty()));
            return new TokenLine(line.itemName().trim(), line.qty(), line.unitPrice(), total);
        }).toList();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
