package com.example.tokencluster.api.dto;

import com.example.tokencluster.persistence.ReloadSummary;

import java.util.List;

public record ClusterInfo(
        String nodeName,
        String clusterName,
        String clusterState,
        int memberCount,
        String coordinator,
        boolean clusterSafe,
        boolean protectionEnabled,
        int minMembers,
        boolean writesAllowed,
        long clusterTime,
        long localTime,
        long clockOffsetMillis,
        String clockWarning,
        List<MemberInfo> members,
        ReloadSummary lastReload) {

    public record MemberInfo(String address, String uuid, String nodeName, boolean local, boolean oldest) {
    }
}
