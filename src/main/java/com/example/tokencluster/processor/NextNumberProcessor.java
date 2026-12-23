package com.example.tokencluster.processor;

import com.hazelcast.map.EntryProcessor;

import java.util.Map;

/**
 * Hands out the next token number of the day from {@code token-counters}.
 * <p>
 * Runs atomically on the owner, so two laptops can never get the same number (the free edition
 * has no CP AtomicLong; this gives the same guarantee for one key). If Hazelcast retries it after
 * a member died, a number may be skipped, which is harmless: numbers stay unique.
 */
public class NextNumberProcessor implements EntryProcessor<String, Long, Long> {

    private static final long serialVersionUID = 1L;

    @Override
    public Long process(Map.Entry<String, Long> entry) {
        long next = (entry.getValue() == null ? 0L : entry.getValue()) + 1;
        entry.setValue(next);
        return next;
    }
}
