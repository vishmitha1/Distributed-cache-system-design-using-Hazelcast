package com.example.tokencluster.model;

import java.io.Serializable;

/**
 * What an entry processor sends back to the caller.
 *
 * @param ok      false when the change was refused (REST maps it to 409)
 * @param changed true only when the processor actually wrote a new value; a repeated call
 *                (retry, double click) returns ok=true, changed=false
 * @param message human readable outcome, shown on the web page
 * @param token   the token as it is after the call (may be null when not found)
 */
public record ProcessorResult(boolean ok, boolean changed, String message, Token token) implements Serializable {

    public static ProcessorResult changed(String message, Token token) {
        return new ProcessorResult(true, true, message, token);
    }

    public static ProcessorResult unchanged(String message, Token token) {
        return new ProcessorResult(true, false, message, token);
    }

    public static ProcessorResult refused(String message, Token token) {
        return new ProcessorResult(false, false, message, token);
    }
}
