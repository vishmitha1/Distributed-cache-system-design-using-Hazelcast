package com.example.tokencluster;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The first laptop starts alone, below min-members=2. The whole app must still start (it once
 * failed creating the map proxies), report "writes refused", and answer cluster data with 503.
 */
@SpringBootTest(properties = {
        "app.node-name=SOLO-1",
        "app.cluster.name=TOKEN-SOLO-TEST",
        "app.cluster.port=5931",
        "app.cluster.interface=127.0.0.1",
        "app.cluster.members=127.0.0.1:5931",
        "app.cluster.min-members=2",
        "spring.datasource.url=jdbc:h2:mem:solo;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class SingleMemberStartupTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void startsAloneAndReportsWritesRefused() throws Exception {
        mvc.perform(get("/api/cluster"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeName").value("SOLO-1"))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.writesAllowed").value(false));
    }

    @Test
    void clusterDataIsRefusedWith503() throws Exception {
        mvc.perform(get("/api/tokens"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("BELOW_MIN_MEMBERS"));

        mvc.perform(post("/api/tokens").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"Nimal\",\"lines\":[{\"itemName\":\"ORS\",\"qty\":1,\"unitPrice\":35}]}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void memberStatsAnswerWithUnknownCounts() throws Exception {
        mvc.perform(get("/api/cluster/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nodeName").value("SOLO-1"))
                .andExpect(jsonPath("$[0].ownedEntries").value(-1));
    }

    @Test
    void localDbCopyStillAnswers() throws Exception {
        mvc.perform(get("/api/local-db/tokens")).andExpect(status().isOk());
    }
}
