package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenOrder;
import com.hazelcast.map.EntryProcessor;

import java.util.Map;
import java.util.Objects;

/**
 * Publishes a token from a laptop's local H2 copy back into the cluster on startup.
 * <p>
 * Why not a plain put: a laptop that was switched off holds an OLD copy. Laptops start in any
 * order, so a blind put from a stale laptop would roll back a token that other laptops already
 * moved on (e.g. ISSUED back to WAITING_PAYMENT). The version check runs on the owner, atomically,
 * so every laptop can publish its copy and only the newest one survives.
 * <p>
 * The incoming token is written as is (no version bump): it is a restore, not a new change.
 */
public class MergeIfNewerProcessor implements EntryProcessor<String, Token, ProcessorResult> {

    private static final long serialVersionUID = 1L;

    private final Token incoming;

    public MergeIfNewerProcessor(Token incoming) {
        this.incoming = incoming;
    }

    @Override
    public ProcessorResult process(Map.Entry<String, Token> entry) {
        Token current = entry.getValue();
        if (current == null) {
            entry.setValue(incoming);
            return ProcessorResult.changed("added v" + incoming.getVersion(), incoming);
        }
        // Same key but a different token (created on another laptop while this one was away):
        // never replace one customer's bill with another's.
        if (current.getCreateRequestId() != null && incoming.getCreateRequestId() != null
                && !Objects.equals(current.getCreateRequestId(), incoming.getCreateRequestId())) {
            return ProcessorResult.refused("conflict: key " + entry.getKey()
                    + " belongs to a different token in the cluster", current);
        }
        if (TokenOrder.isNewer(incoming, current)) {
            entry.setValue(incoming);
            return ProcessorResult.changed("applied v" + incoming.getVersion()
                    + " over v" + current.getVersion(), incoming);
        }
        return ProcessorResult.unchanged("stale: cluster has v" + current.getVersion()
                + ", local copy v" + incoming.getVersion(), current);
    }
}
