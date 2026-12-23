package com.example.tokencluster.cluster;

import com.hazelcast.nio.ObjectDataInput;
import com.hazelcast.nio.ObjectDataOutput;
import com.hazelcast.spi.merge.MergingValue;
import com.hazelcast.spi.merge.SplitBrainMergePolicy;

/**
 * Split brain heal for {@code token-counters}: keep the higher day counter. Taking the lower one
 * would hand out token numbers again that one side already used.
 */
public class HigherCounterMergePolicy implements SplitBrainMergePolicy<Object, MergingValue<Object>, Object> {

    @Override
    public Object merge(MergingValue<Object> mergingValue, MergingValue<Object> existingValue) {
        if (existingValue == null) {
            return mergingValue.getRawValue();
        }
        Long merging = (Long) mergingValue.getDeserializedValue();
        Long existing = (Long) existingValue.getDeserializedValue();
        return value(merging) > value(existing) ? mergingValue.getRawValue() : existingValue.getRawValue();
    }

    private static long value(Long counter) {
        return counter == null ? 0L : counter;
    }

    @Override
    public void writeData(ObjectDataOutput out) {
        // stateless
    }

    @Override
    public void readData(ObjectDataInput in) {
        // stateless
    }
}
