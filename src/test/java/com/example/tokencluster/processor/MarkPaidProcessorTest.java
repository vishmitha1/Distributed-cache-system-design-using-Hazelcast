package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static com.example.tokencluster.processor.Tokens.T2;
import static com.example.tokencluster.processor.Tokens.entry;
import static com.example.tokencluster.processor.Tokens.lockedBy;
import static com.example.tokencluster.processor.Tokens.run;
import static com.example.tokencluster.processor.Tokens.token;
import static org.assertj.core.api.Assertions.assertThat;

class MarkPaidProcessorTest {

    @Test
    void lockingNodePays() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        ProcessorResult result = run(new MarkPaidProcessor("LAPTOP-2", "INV-1", new BigDecimal("50.00"), T2), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.changed()).isTrue();
        Token after = entry.getValue();
        assertThat(after.getStatus()).isEqualTo(TokenStatus.PAID);
        assertThat(after.getInvoiceNo()).isEqualTo("INV-1");
        assertThat(after.getPaidTotal()).isEqualByComparingTo("50.00");
        assertThat(after.getPaidByNode()).isEqualTo("LAPTOP-2");
        assertThat(after.getPaidAt()).isEqualTo(T2);
        assertThat(after.getVersion()).isEqualTo(3);
    }

    @Test
    void missingPaidTotalDefaultsToBillTotal() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        run(new MarkPaidProcessor("LAPTOP-2", "INV-1", null, T2), entry);

        assertThat(entry.getValue().getPaidTotal()).isEqualByComparingTo("42.50");
    }

    @Test
    void sameInvoiceTwiceIsIdempotent() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));
        MarkPaidProcessor pay = new MarkPaidProcessor("LAPTOP-2", "INV-1", null, T2);

        run(pay, entry);
        Token afterFirst = entry.getValue();
        ProcessorResult second = run(pay, entry);

        assertThat(second.ok()).isTrue();
        assertThat(second.changed()).isFalse();
        assertThat(entry.getValue()).isEqualTo(afterFirst);
    }

    @Test
    void differentInvoiceOnPaidTokenIsRefused() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));
        run(new MarkPaidProcessor("LAPTOP-2", "INV-1", null, T2), entry);

        ProcessorResult result = run(new MarkPaidProcessor("LAPTOP-2", "INV-2", null, T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(result.message()).contains("INV-1");
        assertThat(entry.getValue().getInvoiceNo()).isEqualTo("INV-1");
        assertThat(entry.getValue().getVersion()).isEqualTo(3);
    }

    @Test
    void tokenLockedByAnotherNodeIsRefused() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        ProcessorResult result = run(new MarkPaidProcessor("LAPTOP-3", "INV-9", null, T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(result.message()).isEqualTo("being paid at LAPTOP-2");
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
    }

    @Test
    void unlockedTokenIsRefused() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));

        ProcessorResult result = run(new MarkPaidProcessor("LAPTOP-2", "INV-1", null, T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(entry.getValue().getVersion()).isEqualTo(1);
    }
}
