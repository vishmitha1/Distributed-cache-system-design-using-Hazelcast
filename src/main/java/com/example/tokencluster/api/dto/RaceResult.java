package com.example.tokencluster.api.dto;

import java.util.List;

/** {@code succeeded} must be exactly 1. */
public record RaceResult(String key, int racers, long succeeded, String winner, List<String> results) {
}
