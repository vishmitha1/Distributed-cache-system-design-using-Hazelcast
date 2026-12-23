package com.example.tokencluster.model;

/**
 * The single "which copy is newer" rule, shared by the split-brain merge policy and the
 * startup reload so they can never disagree.
 */
public final class TokenOrder {

    private TokenOrder() {
    }

    /** True when {@code candidate} should replace {@code current}. */
    public static boolean isNewer(Token candidate, Token current) {
        if (current == null) {
            return candidate != null;
        }
        if (candidate == null) {
            return false;
        }
        if (candidate.getVersion() != current.getVersion()) {
            return candidate.getVersion() > current.getVersion();
        }
        return rank(candidate) > rank(current);
    }

    private static int rank(Token token) {
        return token.getStatus() == null ? -1 : token.getStatus().rank();
    }
}
