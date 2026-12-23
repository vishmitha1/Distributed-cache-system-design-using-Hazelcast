package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.example.tokencluster.processor.Tokens.T1;
import static com.example.tokencluster.processor.Tokens.T2;
import static com.example.tokencluster.processor.Tokens.entry;
import static com.example.tokencluster.processor.Tokens.lockedBy;
import static com.example.tokencluster.processor.Tokens.run;
import static com.example.tokencluster.processor.Tokens.token;
import static org.assertj.core.api.Assertions.assertThat;

class VoidProcessorTest {

    @Test
    void waitingTokenIsCancelled() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));

        ProcessorResult result = run(new VoidProcessor("LAPTOP-1", T1), entry);

        assertThat(result.ok()).isTrue();
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.CANCELLED);
        assertThat(entry.getValue().getVersion()).isEqualTo(2);
    }

    @Test
    void runningTwiceIsIdempotent() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));
        VoidProcessor voidIt = new VoidProcessor("LAPTOP-1", T1);

        run(voidIt, entry);
        ProcessorResult retry = run(voidIt, entry);

        assertThat(retry.ok()).isTrue();
        assertThat(retry.changed()).isFalse();
        assertThat(entry.getValue().getVersion()).isEqualTo(2);
    }

    @Test
    void secondVoidFromANewCallIsRefused() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));
        run(new VoidProcessor("LAPTOP-1", T1), entry);

        ProcessorResult result = run(new VoidProcessor("LAPTOP-1", T2), entry);

        assertThat(result.ok()).isFalse();
    }

    @Test
    void tokenInPaymentCannotBeVoided() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        ProcessorResult result = run(new VoidProcessor("LAPTOP-1", T1), entry);

        assertThat(result.ok()).isFalse();
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
        assertThat(entry.getValue().getVersion()).isEqualTo(2);
    }
}
