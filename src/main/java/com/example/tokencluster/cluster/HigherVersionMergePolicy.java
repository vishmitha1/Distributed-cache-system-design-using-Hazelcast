package com.example.tokencluster.cluster;

import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenOrder;
import com.hazelcast.nio.ObjectDataInput;
import com.hazelcast.nio.ObjectDataOutput;
import com.hazelcast.spi.merge.MergingValue;
import com.hazelcast.spi.merge.SplitBrainMergePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Split brain heal for {@code tokens}: keep the copy with the higher version; on a tie, the one
 * further along the flow (ISSUED > PAID > IN_PAYMENT > WAITING_PAYMENT > CANCELLED).
 * <p>
 * Hazelcast creates this class by name on each member (it must have a public no-arg constructor
 * and nothing to serialise). The rule itself lives in {@link TokenOrder}, shared with the reload.
 */
public class HigherVersionMergePolicy implements SplitBrainMergePolicy<Object, MergingValue<Object>, Object> {

    private static final Logger log = LoggerFactory.getLogger(HigherVersionMergePolicy.class);

    @Override
    public Object merge(MergingValue<Object> mergingValue, MergingValue<Object> existingValue) {
        if (existingValue == null) {
            return mergingValue.getRawValue();
        }
        Token merging = (Token) mergingValue.getDeserializedValue();
        Token existing = (Token) existingValue.getDeserializedValue();
        boolean takeMerging = TokenOrder.isNewer(merging, existing);
        log.info("Split-brain merge {}: incoming v{} {} vs existing v{} {} -> keep {}",
                key(merging, existing), version(merging), status(merging), version(existing), status(existing),
                takeMerging ? "incoming" : "existing");
        return takeMerging ? mergingValue.getRawValue() : existingValue.getRawValue();
    }

    private static String key(Token a, Token b) {
        return a != null ? a.getKey() : b != null ? b.getKey() : "?";
    }

    private static Object version(Token token) {
        return token == null ? "-" : token.getVersion();
    }

    private static Object status(Token token) {
        return token == null ? "-" : token.getStatus();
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
