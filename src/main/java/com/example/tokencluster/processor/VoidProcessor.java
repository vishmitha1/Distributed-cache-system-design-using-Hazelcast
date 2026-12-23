package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;

import java.time.Instant;
import java.util.Map;

/** WAITING_PAYMENT → CANCELLED. A token in payment or already paid cannot be voided. */
public class VoidProcessor extends TokenChangeProcessor {

    private static final long serialVersionUID = 1L;

    public VoidProcessor(String node, Instant at) {
        super(node, at);
    }

    @Override
    protected ProcessorResult apply(Token current, Map.Entry<String, Token> entry) {
        if (current.getStatus() == TokenStatus.WAITING_PAYMENT) {
            return commit(entry, current.toBuilder().status(TokenStatus.CANCELLED), "voided by " + node);
        }
        // Retry of this same call after a member died (see MarkIssuedProcessor).
        if (current.getStatus() == TokenStatus.CANCELLED
                && node.equals(current.getLastChangedByNode()) && at.equals(current.getLastChangedAt())) {
            return ProcessorResult.unchanged("voided by " + node, current);
        }
        return ProcessorResult.refused("only a WAITING_PAYMENT token can be voided (token is "
                + current.getStatus() + ")", current);
    }
}
