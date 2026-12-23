package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;

import java.time.Instant;
import java.util.Map;

/** WAITING_PAYMENT → IN_PAYMENT: the payment counter takes the token. */
public class LockProcessor extends TokenChangeProcessor {

    private static final long serialVersionUID = 1L;

    public LockProcessor(String node, Instant at) {
        super(node, at);
    }

    @Override
    protected ProcessorResult apply(Token current, Map.Entry<String, Token> entry) {
        return switch (current.getStatus()) {
            case WAITING_PAYMENT -> commit(entry, current.toBuilder()
                    .status(TokenStatus.IN_PAYMENT)
                    .lockedByNode(node)
                    .lockedAt(at), "locked by " + node);
            // Same node again (double click, or a retry after the owner died): already ours, no new version.
            case IN_PAYMENT -> node.equals(current.getLockedByNode())
                    ? ProcessorResult.unchanged("already locked by " + node, current)
                    : ProcessorResult.refused("being paid at " + current.getLockedByNode(), current);
            default -> ProcessorResult.refused("cannot lock: token is " + current.getStatus(), current);
        };
    }
}
