package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.example.tokencluster.processor.Tokens.T1;
import static com.example.tokencluster.processor.Tokens.T2;
import static com.example.tokencluster.processor.Tokens.entry;
import static com.example.tokencluster.processor.Tokens.run;
import static com.example.tokencluster.processor.Tokens.token;
import static org.assertj.core.api.Assertions.assertThat;

class MarkIssuedProcessorTest {

    @Test
    void paidTokenIsIssued() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.PAID, 3));

        ProcessorResult result = run(new MarkIssuedProcessor("LAPTOP-3", T1), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.changed()).isTrue();
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.ISSUED);
        assertThat(entry.getValue().getIssuedByNode()).isEqualTo("LAPTOP-3");
        assertThat(entry.getValue().getIssuedAt()).isEqualTo(T1);
        assertThat(entry.getValue().getVersion()).isEqualTo(4);
    }

    @Test
    void secondIssueIsRefused() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.PAID, 3));
        run(new MarkIssuedProcessor("LAPTOP-3", T1), entry);

        // A new click (new timestamp), even on the same laptop: medicine must not be handed over twice.
        ProcessorResult result = run(new MarkIssuedProcessor("LAPTOP-3", T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(result.message()).isEqualTo("already issued at " + T1 + " by LAPTOP-3");
        assertThat(entry.getValue().getVersion()).isEqualTo(4);
    }

    @Test
    void retryOfTheSameCallIsIdempotent() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.PAID, 3));
        MarkIssuedProcessor issue = new MarkIssuedProcessor("LAPTOP-3", T1);

        run(issue, entry);
        Token afterFirst = entry.getValue();
        ProcessorResult retry = run(issue, entry);

        assertThat(retry.ok()).isTrue();
        assertThat(retry.changed()).isFalse();
        assertThat(entry.getValue()).isEqualTo(afterFirst);
    }

    @Test
    void unpaidTokenIsRefused() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.IN_PAYMENT, 2));

        ProcessorResult result = run(new MarkIssuedProcessor("LAPTOP-3", T1), entry);

        assertThat(result.ok()).isFalse();
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
    }
}
