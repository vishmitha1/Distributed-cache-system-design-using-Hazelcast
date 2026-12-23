package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.example.tokencluster.processor.Tokens.T2;
import static com.example.tokencluster.processor.Tokens.entry;
import static com.example.tokencluster.processor.Tokens.lockedBy;
import static com.example.tokencluster.processor.Tokens.run;
import static com.example.tokencluster.processor.Tokens.token;
import static org.assertj.core.api.Assertions.assertThat;

class ReleaseProcessorTest {

    @Test
    void lockingNodeReleases() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        ProcessorResult result = run(new ReleaseProcessor("LAPTOP-2", false, T2), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.changed()).isTrue();
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.WAITING_PAYMENT);
        assertThat(entry.getValue().getLockedByNode()).isNull();
        assertThat(entry.getValue().getVersion()).isEqualTo(3);
    }

    @Test
    void otherNodeIsRefused() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        ProcessorResult result = run(new ReleaseProcessor("LAPTOP-3", false, T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(result.message()).startsWith("being paid at LAPTOP-2");
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
        assertThat(entry.getValue().getVersion()).isEqualTo(2);
    }

    @Test
    void supervisorForceReleasesAnotherNodesLock() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));

        ProcessorResult result = run(new ReleaseProcessor("LAPTOP-3", true, T2), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.message()).contains("force released");
        assertThat(entry.getValue().getStatus()).isEqualTo(TokenStatus.WAITING_PAYMENT);
        assertThat(entry.getValue().getLastChangedByNode()).isEqualTo("LAPTOP-3");
    }

    @Test
    void runningTwiceIsIdempotent() {
        Map.Entry<String, Token> entry = entry(lockedBy("LAPTOP-2", 2));
        ReleaseProcessor release = new ReleaseProcessor("LAPTOP-2", false, T2);

        run(release, entry);
        ProcessorResult second = run(release, entry);

        assertThat(second.ok()).isTrue();
        assertThat(second.changed()).isFalse();
        assertThat(entry.getValue().getVersion()).isEqualTo(3);
    }

    @Test
    void paidTokenCannotBeReleased() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.PAID, 3));

        ProcessorResult result = run(new ReleaseProcessor("LAPTOP-2", true, T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(entry.getValue().getVersion()).isEqualTo(3);
    }
}
