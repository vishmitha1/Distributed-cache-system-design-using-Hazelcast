package com.example.tokencluster.processor;

import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.hazelcast.map.EntryProcessor;

import java.time.Instant;
import java.util.Map;

/**
 * Base for the status changes (lock, release, pay, issue, void).
 * <p>
 * Why an entry processor and not get → change → put: the processor runs on the partition
 * owner while the key is held by that partition's single thread, so two counters changing the
 * same token are serialised by Hazelcast itself. A get/put pair from two laptops could both
 * read WAITING_PAYMENT and both "win" the lock.
 * <p>
 * Why the timestamp is a constructor argument: Hazelcast runs the same processor again on the
 * backup replica ({@link #getBackupProcessor()} returns {@code this}), and retries it on the new
 * owner when a member dies mid call. Reading the clock inside {@code process} would give the
 * backup a different value than the primary; a fixed {@code at} keeps both copies identical and
 * lets a retry recognise its own earlier write.
 * <p>
 * No Spring dependencies: instances are serialised and executed on other laptops.
 */
public abstract class TokenChangeProcessor implements EntryProcessor<String, Token, ProcessorResult> {

    private static final long serialVersionUID = 1L;

    protected final String node;
    protected final Instant at;

    protected TokenChangeProcessor(String node, Instant at) {
        this.node = node;
        this.at = at;
    }

    @Override
    public final ProcessorResult process(Map.Entry<String, Token> entry) {
        Token current = entry.getValue();
        if (current == null) {
            return ProcessorResult.refused("token " + entry.getKey() + " not found", null);
        }
        return apply(current, entry);
    }

    protected abstract ProcessorResult apply(Token current, Map.Entry<String, Token> entry);

    /** Writes the changed copy. Version and last-changed are set here so no processor can forget them. */
    protected ProcessorResult commit(Map.Entry<String, Token> entry, Token.TokenBuilder changed, String message) {
        Token updated = changed
                .version(entry.getValue().getVersion() + 1)
                .lastChangedByNode(node)
                .lastChangedAt(at)
                .build();
        entry.setValue(updated);
        return ProcessorResult.changed(message, updated);
    }
}
