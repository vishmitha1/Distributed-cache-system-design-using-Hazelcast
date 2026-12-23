package com.example.tokencluster.api;

import com.example.tokencluster.model.Token;

/** A processor said no (e.g. "being paid at LAPTOP-2"). Mapped to 409. */
public class TokenRefusedException extends RuntimeException {

    private final transient Token token;

    public TokenRefusedException(String message, Token token) {
        super(message);
        this.token = token;
    }

    public Token token() {
        return token;
    }
}
