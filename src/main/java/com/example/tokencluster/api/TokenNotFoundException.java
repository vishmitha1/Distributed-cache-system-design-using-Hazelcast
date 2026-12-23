package com.example.tokencluster.api;

/** Mapped to 404. */
public class TokenNotFoundException extends RuntimeException {

    public TokenNotFoundException(String key) {
        super("token " + key + " not found");
    }
}
