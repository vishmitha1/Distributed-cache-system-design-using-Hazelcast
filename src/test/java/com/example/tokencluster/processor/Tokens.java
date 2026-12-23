package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import com.hazelcast.map.EntryProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.AbstractMap;
import java.util.Map;

/** Test fixtures: a token in a given state, held in a plain Map.Entry like the one Hazelcast passes in. */
final class Tokens {

    static final String KEY = "20261223-001";
    static final Instant T1 = Instant.parse("2026-12-23T08:00:00Z");
    static final Instant T2 = Instant.parse("2026-12-23T08:05:00Z");

    private Tokens() {
    }

    static Token token(TokenStatus status, long version) {
        return Token.builder()
                .key(KEY).tokenNo(1).date("20261223")
                .status(status).version(version)
                .customerName("Nimal").billTotal(new BigDecimal("42.50"))
                .createdAtNode("LAPTOP-1").createRequestId("req-1")
                .build();
    }

    static Token lockedBy(String node, long version) {
        return token(TokenStatus.IN_PAYMENT, version).toBuilder().lockedByNode(node).lockedAt(T1).build();
    }

    static Map.Entry<String, Token> entry(Token token) {
        return new AbstractMap.SimpleEntry<>(KEY, token);
    }

    static ProcessorResult run(EntryProcessor<String, Token, ProcessorResult> processor, Map.Entry<String, Token> entry) {
        return processor.process(entry);
    }
}
