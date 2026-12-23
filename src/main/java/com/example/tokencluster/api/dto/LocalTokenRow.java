package com.example.tokencluster.api.dto;

import java.time.Instant;

/** One row of this laptop's H2 copy. */
public record LocalTokenRow(String key, String status, long version, String tokenDate, Instant savedAt) {
}
