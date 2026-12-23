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

class LockProcessorTest {

    @Test
    void locksAWaitingToken() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));

        ProcessorResult result = run(new LockProcessor("LAPTOP-2", T1), entry);

        assertThat(result.ok()).isTrue();
        assertThat(result.changed()).isTrue();
        Token after = entry.getValue();
        assertThat(after.getStatus()).isEqualTo(TokenStatus.IN_PAYMENT);
        assertThat(after.getLockedByNode()).isEqualTo("LAPTOP-2");
        assertThat(after.getLockedAt()).isEqualTo(T1);
        assertThat(after.getVersion()).isEqualTo(2);
        assertThat(after.getLastChangedByNode()).isEqualTo("LAPTOP-2");
        assertThat(after.getLastChangedAt()).isEqualTo(T1);
    }

    @Test
    void sameNodeTwiceIsIdempotent() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));
        LockProcessor lock = new LockProcessor("LAPTOP-2", T1);

        run(lock, entry);
        Token afterFirst = entry.getValue();
        ProcessorResult second = run(lock, entry);

        assertThat(second.ok()).isTrue();
        assertThat(second.changed()).isFalse();
        assertThat(entry.getValue()).isEqualTo(afterFirst);
        assertThat(entry.getValue().getVersion()).isEqualTo(2);
    }

    @Test
    void otherNodeIsRefused() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.WAITING_PAYMENT, 1));
        run(new LockProcessor("LAPTOP-2", T1), entry);

        ProcessorResult result = run(new LockProcessor("LAPTOP-3", T2), entry);

        assertThat(result.ok()).isFalse();
        assertThat(result.message()).isEqualTo("being paid at LAPTOP-2");
        assertThat(entry.getValue().getLockedByNode()).isEqualTo("LAPTOP-2");
        assertThat(entry.getValue().getVersion()).isEqualTo(2);
    }

    @Test
    void paidTokenCannotBeLocked() {
        Map.Entry<String, Token> entry = entry(token(TokenStatus.PAID, 4));

        ProcessorResult result = run(new LockProcessor("LAPTOP-2", T1), entry);

        assertThat(result.ok()).isFalse();
        assertThat(entry.getValue().getVersion()).isEqualTo(4);
    }

    @Test
    void missingTokenIsRefusedWithoutCreatingIt() {
        Map.Entry<String, Token> entry = entry(null);

        ProcessorResult result = run(new LockProcessor("LAPTOP-2", T1), entry);

        assertThat(result.ok()).isFalse();
        assertThat(result.token()).isNull();
        assertThat(entry.getValue()).isNull();
    }

    @Test
    void backupReplicaEndsIdenticalToPrimary() {
        // Hazelcast runs the same processor instance on the backup copy: both must end up equal.
        Map.Entry<String, Token> primary = entry(token(TokenStatus.WAITING_PAYMENT, 1));
        Map.Entry<String, Token> backup = entry(token(TokenStatus.WAITING_PAYMENT, 1));
        LockProcessor lock = new LockProcessor("LAPTOP-2", T1);

        run(lock, primary);
        run(lock.getBackupProcessor(), backup);

        assertThat(backup.getValue()).isEqualTo(primary.getValue());
    }
}
