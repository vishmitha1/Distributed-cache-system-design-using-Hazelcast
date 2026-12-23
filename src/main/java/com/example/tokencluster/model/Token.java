package com.example.tokencluster.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A priced bill shared by the prescription, payment and issue counters.
 * <p>
 * Java {@link Serializable} instead of Compact: the entry processors must be Serializable anyway,
 * and it needs no schema registration. See README "Serialization choice".
 * <p>
 * Treat instances read from the map as values: processors build a changed copy with
 * {@link #toBuilder()} and call {@code entry.setValue(copy)}.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Token implements Serializable {

    private static final long serialVersionUID = 1L;

    private String key;
    private int tokenNo;
    private String date;

    private TokenStatus status;
    /** Starts at 1 and goes up by one on every change. Decides which copy wins on merge and reload. */
    private long version;

    private String customerName;
    private List<TokenLine> lines;
    private BigDecimal billTotal;

    private String createdBy;
    private String createdAtNode;
    private Instant createdAt;
    /**
     * Unique id of the create request. Lets a retried putIfAbsent recognise its own token, and lets
     * reload detect a different token that reused the same key.
     */
    private String createRequestId;

    private String lockedByNode;
    private Instant lockedAt;

    private String invoiceNo;
    private BigDecimal paidTotal;
    private String paidByNode;
    private Instant paidAt;

    private String issuedByNode;
    private Instant issuedAt;

    private String lastChangedByNode;
    private Instant lastChangedAt;
}
