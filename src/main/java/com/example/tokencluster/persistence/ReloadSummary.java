package com.example.tokencluster.persistence;

import java.time.Instant;

/** Outcome of the startup reload, logged and shown on the web page. */
public record ReloadSummary(String date, int loaded, int applied, int stale, int conflicts,
                            long counterAfter, int localCaughtUp, Instant finishedAt) {
}
