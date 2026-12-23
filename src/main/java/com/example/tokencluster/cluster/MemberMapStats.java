package com.example.tokencluster.cluster;

import java.io.Serializable;

/** How much of the {@code tokens} map one member holds. Sent back from every member. */
public record MemberMapStats(String uuid, String address, String nodeName,
                             long ownedEntries, long backupEntries, long heapCostBytes) implements Serializable {
}
