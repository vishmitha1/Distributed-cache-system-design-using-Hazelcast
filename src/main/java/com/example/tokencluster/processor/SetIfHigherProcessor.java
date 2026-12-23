package com.example.tokencluster.processor;

import com.hazelcast.map.EntryProcessor;

import java.util.Map;

/**
 * Restores a day counter after a full restart: raises it to {@code value} but never lowers it,
 * so a laptop with an old H2 copy cannot make the counter hand out numbers already used.
 * Returns the counter value after the call.
 */
public class SetIfHigherProcessor implements EntryProcessor<String, Long, Long> {

    private static final long serialVersionUID = 1L;

    private final long value;

    public SetIfHigherProcessor(long value) {
        this.value = value;
    }

    @Override
    public Long process(Map.Entry<String, Long> entry) {
        long current = entry.getValue() == null ? 0L : entry.getValue();
        if (value > current) {
            entry.setValue(value);
            return value;
        }
        return current;
    }
}
