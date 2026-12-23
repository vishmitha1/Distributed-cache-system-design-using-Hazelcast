package com.example.tokencluster.model;

/**
 * Token life cycle. The rank is only used to break a tie between two copies of the same
 * token that have the same version (split brain heal, reload): the copy further along the
 * flow wins, because money may already have been taken for it.
 */
public enum TokenStatus {
    CANCELLED(0),
    WAITING_PAYMENT(1),
    IN_PAYMENT(2),
    PAID(3),
    ISSUED(4);

    private final int rank;

    TokenStatus(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }
}
