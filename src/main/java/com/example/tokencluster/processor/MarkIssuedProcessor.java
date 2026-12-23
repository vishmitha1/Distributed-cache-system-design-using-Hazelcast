package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;

import java.time.Instant;
import java.util.Map;

/** PAID → ISSUED: the issue counter hands the medicine over. */
public class MarkIssuedProcessor extends TokenChangeProcessor {

    private static final long serialVersionUID = 1L;

    public MarkIssuedProcessor(String node, Instant at) {
        super(node, at);
    }

    @Override
    protected ProcessorResult apply(Token current, Map.Entry<String, Token> entry) {
        return switch (current.getStatus()) {
            case PAID -> commit(entry, current.toBuilder()
                    .status(TokenStatus.ISSUED)
                    .issuedByNode(node)
                    .issuedAt(at), "issued at " + node);
            case ISSUED -> isRetryOfThisCall(current)
                    ? ProcessorResult.unchanged("issued at " + node, current)
                    : ProcessorResult.refused("already issued at " + current.getIssuedAt()
                            + " by " + current.getIssuedByNode(), current);
            default -> ProcessorResult.refused("cannot issue: token is " + current.getStatus()
                    + " (must be PAID)", current);
        };
    }

    /**
     * A second issue must be refused (medicine handed over twice), but Hazelcast may re-run THIS
     * call on a new owner after a member died. Same node + same call timestamp means it is that
     * retry, so report success instead of a false "already issued".
     */
    private boolean isRetryOfThisCall(Token current) {
        return node.equals(current.getIssuedByNode()) && at.equals(current.getIssuedAt());
    }
}
