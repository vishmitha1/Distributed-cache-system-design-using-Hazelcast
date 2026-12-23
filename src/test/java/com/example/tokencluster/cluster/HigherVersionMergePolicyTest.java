package com.example.tokencluster.cluster;

import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import com.hazelcast.spi.merge.MergingValue;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HigherVersionMergePolicyTest {

    private final HigherVersionMergePolicy policy = new HigherVersionMergePolicy();

    @Test
    void higherVersionWins() {
        MergingValue<Object> incoming = value(TokenStatus.PAID, 3, "incoming");
        MergingValue<Object> existing = value(TokenStatus.ISSUED, 2, "existing");

        assertThat(policy.merge(incoming, existing)).isEqualTo("incoming");
        assertThat(policy.merge(existing, incoming)).isEqualTo("incoming");
    }

    @Test
    void tieIsBrokenByStatusRank() {
        MergingValue<Object> paid = value(TokenStatus.PAID, 3, "paid");
        MergingValue<Object> inPayment = value(TokenStatus.IN_PAYMENT, 3, "inPayment");

        assertThat(policy.merge(paid, inPayment)).isEqualTo("paid");
        assertThat(policy.merge(inPayment, paid)).isEqualTo("paid");
    }

    @Test
    void fullRankOrderOnATie() {
        // ISSUED > PAID > IN_PAYMENT > WAITING_PAYMENT > CANCELLED
        TokenStatus[] ascending = {TokenStatus.CANCELLED, TokenStatus.WAITING_PAYMENT, TokenStatus.IN_PAYMENT,
                TokenStatus.PAID, TokenStatus.ISSUED};
        for (int i = 1; i < ascending.length; i++) {
            MergingValue<Object> lower = value(ascending[i - 1], 2, "lower");
            MergingValue<Object> higher = value(ascending[i], 2, "higher");
            assertThat(policy.merge(lower, higher)).as(ascending[i] + " over " + ascending[i - 1]).isEqualTo("higher");
            assertThat(policy.merge(higher, lower)).as(ascending[i] + " over " + ascending[i - 1]).isEqualTo("higher");
        }
    }

    @Test
    void identicalCopiesKeepTheExistingOne() {
        MergingValue<Object> incoming = value(TokenStatus.PAID, 3, "incoming");
        MergingValue<Object> existing = value(TokenStatus.PAID, 3, "existing");

        assertThat(policy.merge(incoming, existing)).isEqualTo("existing");
    }

    @Test
    void entryOnlyOnTheMergingSideIsTaken() {
        MergingValue<Object> incoming = value(TokenStatus.WAITING_PAYMENT, 1, "incoming");

        assertThat(policy.merge(incoming, null)).isEqualTo("incoming");
    }

    @Test
    void counterPolicyKeepsTheHigherCounter() {
        HigherCounterMergePolicy counters = new HigherCounterMergePolicy();
        MergingValue<Object> seven = counter(7L, "seven");
        MergingValue<Object> nine = counter(9L, "nine");

        assertThat(counters.merge(seven, nine)).isEqualTo("nine");
        assertThat(counters.merge(nine, seven)).isEqualTo("nine");
    }

    /** rawValue stands in for the serialised value Hazelcast stores; the policy must return one of them. */
    @SuppressWarnings("unchecked")
    private static MergingValue<Object> value(TokenStatus status, long version, String rawValue) {
        Token token = Token.builder().key("20261223-001").status(status).version(version).build();
        MergingValue<Object> value = mock(MergingValue.class);
        when(value.getDeserializedValue()).thenReturn(token);
        when(value.getRawValue()).thenReturn(rawValue);
        return value;
    }

    @SuppressWarnings("unchecked")
    private static MergingValue<Object> counter(long count, String rawValue) {
        MergingValue<Object> value = mock(MergingValue.class);
        when(value.getDeserializedValue()).thenReturn(count);
        when(value.getRawValue()).thenReturn(rawValue);
        return value;
    }
}
