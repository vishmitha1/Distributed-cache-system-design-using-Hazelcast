package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.example.tokencluster.processor.Tokens.entry;
import static com.example.tokencluster.processor.Tokens.run;
import static com.example.tokencluster.processor.Tokens.token;
import static org.assertj.core.api.Assertions.assertThat;

class MergeIfNewerProcessorTest {

    @Test
    void missingEntryIsAdded() {
        Map.Entry<String, Token> entry = entry(null);
        Token local = token(TokenStatus.PAID, 3);

        ProcessorResult result = run(new MergeIfNewerProcessor(local), entry);

        assertThat(result.changed()).isTrue();
        assertThat(entry.getValue()).isEqualTo(local);
    }

    @Test
    void higherVersionIsAppliedAsIs() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.IN_PAYMENT, 2));
        Token local = token(TokenStatus.PAID, 3);

        ProcessorResult result = run(new MergeIfNewerProcessor(local), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.changed()).isTrue();
        assertThat(entry.getValue()).isEqualTo(local);
        assertThat(entry.getValue().getVersion()).isEqualTo(3); // a restore, not a new change: no bump
    }

    @Test
    void olderVersionIsIgnored() {
        Token cluster = token(TokenStatus.ISSUED, 4);
        Map.Entry<String, Token> entry = entry(cluster);

        ProcessorResult result = run(new MergeIfNewerProcessor(token(TokenStatus.WAITING_PAYMENT, 1)), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.changed()).isFalse();
        assertThat(result.message()).startsWith("stale");
        assertThat(entry.getValue()).isEqualTo(cluster);
    }

    @Test
    void sameVersionHigherStatusWins() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.IN_PAYMENT, 3));

        ProcessorResult result = run(new MergeIfNewerProcessor(token(TokenStatus.PAID, 3)), entry);

        assertThat(result.changed()).isTrue();
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.PAID);
    }

    @Test
    void sameVersionSameStatusIsStale() {
        Token cluster = token(TokenStatus.PAID, 3);
        Map.Entry<String, Token> entry = entry(cluster);

        ProcessorResult result = run(new MergeIfNewerProcessor(token(TokenStatus.PAID, 3)), entry);

        assertThat(result.changed()).isFalse();
    }

    @Test
    void differentTokenUnderSameKeyIsAConflict() {
        Token cluster = token(TokenStatus.WAITING_PAYMENT, 1);
        Map.Entry<String, Token> entry = entry(cluster);
        Token other = token(TokenStatus.PAID, 5).toBuilder().createRequestId("req-OTHER").build();

        ProcessorResult result = run(new MergeIfNewerProcessor(other), entry);

        assertThat(result.ok()).isFalse();
        assertThat(entry.getValue()).isEqualTo(cluster);
    }

    @Test
    void runningTwiceIsIdempotent() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.IN_PAYMENT, 2));
        MergeIfNewerProcessor merge = new MergeIfNewerProcessor(token(TokenStatus.PAID, 3));

        run(merge, entry);
        ProcessorResult second = run(merge, entry);

        assertThat(second.changed()).isFalse();
        assertThat(entry.getValue().getVersion()).isEqualTo(3);
    }
}
