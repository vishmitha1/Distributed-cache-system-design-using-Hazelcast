package com.example.tokencluster.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * This laptop's copy of one token. The full token is kept as JSON; key, status, version and date
 * are separate columns so the version check and "today's tokens" need no JSON parsing.
 */
@Entity
@Table(name = "t_token")
@Getter
@Setter
@NoArgsConstructor
public class TokenEntity {

    @Id
    @Column(name = "token_key", length = 32)
    private String tokenKey;

    @Column(length = 20, nullable = false)
    private String status;

    @Column(nullable = false)
    private long version;

    @Column(name = "token_date", length = 8, nullable = false)
    private String tokenDate;

    @Lob
    @Column(nullable = false)
    private String payload;

    @Column(name = "saved_at", nullable = false)
    private Instant savedAt;
}
