package com.example.tokencluster.api;

import com.example.tokencluster.api.dto.ClusterInfo;
import com.example.tokencluster.cluster.MemberMapStats;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/cluster")
public class ClusterController {

    private final ClusterInfoService clusterInfo;

    public ClusterController(ClusterInfoService clusterInfo) {
        this.clusterInfo = clusterInfo;
    }

    @GetMapping
    public ClusterInfo info() {
        return clusterInfo.info();
    }

    @GetMapping("/stats")
    public List<MemberMapStats> stats() {
        return clusterInfo.stats();
    }
}
