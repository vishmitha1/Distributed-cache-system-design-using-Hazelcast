package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** IN_PAYMENT (locked by this node) → PAID. */
public class MarkPaidProcessor extends TokenChangeProcessor {

    private static final long serialVersionUID = 1L;

    private final String invoiceNo;
    private final BigDecimal paidTotal;

    public MarkPaidProcessor(String node, String invoiceNo, BigDecimal paidTotal, Instant at) {
        super(node, at);
        this.invoiceNo = invoiceNo;
        this.paidTotal = paidTotal;
    }

    @Override
    protected ProcessorResult apply(Token current, Map.Entry<String, Token> entry) {
        return switch (current.getStatus()) {
            case IN_PAYMENT -> node.equals(current.getLockedByNode())
                    ? commit(entry, current.toBuilder()
                            .status(TokenStatus.PAID)
                            .invoiceNo(invoiceNo)
                            .paidTotal(paidTotal != null ? paidTotal : current.getBillTotal())
                            .paidByNode(node)
                            .paidAt(at)
                            .lockedByNode(null)
                            .lockedAt(null), "paid with invoice " + invoiceNo)
                    : ProcessorResult.refused("being paid at " + current.getLockedByNode(), current);
            // The invoice number identifies the payment: same invoice again is a repeat, not a second payment.
            case PAID -> invoiceNo.equals(current.getInvoiceNo())
                    ? ProcessorResult.unchanged("already paid with invoice " + invoiceNo, current)
                    : ProcessorResult.refused("already paid with invoice " + current.getInvoiceNo()
                            + " at " + current.getPaidByNode(), current);
            case WAITING_PAYMENT -> ProcessorResult.refused("lock the token before paying", current);
            default -> ProcessorResult.refused("cannot pay: token is " + current.getStatus(), current);
        };
    }
}
