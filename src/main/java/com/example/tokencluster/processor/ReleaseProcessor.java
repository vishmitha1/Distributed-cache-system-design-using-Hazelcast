package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;

import java.time.Instant;
import java.util.Map;

/** IN_PAYMENT → WAITING_PAYMENT. Only the locking node, or a supervisor with {@code force}. */
public class ReleaseProcessor extends TokenChangeProcessor {

    private static final long serialVersionUID = 1L;

    private final boolean force;

    public ReleaseProcessor(String node, boolean force, Instant at) {
        super(node, at);
        this.force = force;
    }

    @Override
    protected ProcessorResult apply(Token current, Map.Entry<String, Token> entry) {
        return switch (current.getStatus()) {
            // Already released (repeat or retry): nothing to do.
            case WAITING_PAYMENT -> ProcessorResult.unchanged("already waiting for payment", current);
            case IN_PAYMENT -> {
                String lockedBy = current.getLockedByNode();
                if (!force && !node.equals(lockedBy)) {
                    yield ProcessorResult.refused("being paid at " + lockedBy
                            + "; only " + lockedBy + " or a forced release can release it", current);
                }
                String message = node.equals(lockedBy) ? "released" : "force released (was locked by " + lockedBy + ")";
                yield commit(entry, current.toBuilder()
                        .status(TokenStatus.WAITING_PAYMENT)
                        .lockedByNode(null)
                        .lockedAt(null), message);
            }
            default -> ProcessorResult.refused("cannot release: token is " + current.getStatus(), current);
        };
    }
}
