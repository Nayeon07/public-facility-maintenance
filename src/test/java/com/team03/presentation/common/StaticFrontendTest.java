package com.team03.presentation.common;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class StaticFrontendTest {
    @Autowired
    private MockMvc mvc;

    @Test
    void servesDashboardAndStaticAssets() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"issue-form\"")))
                .andExpect(content().string(containsString("data-view=\"facility-manager\"")))
                .andExpect(content().string(containsString("data-panel=\"facility-manager\"")))
                .andExpect(content().string(containsString("data-view=\"assignment\"")))
                .andExpect(content().string(containsString("data-view=\"maintenance\"")))
                .andExpect(content().string(containsString("id=\"manager-records\"")))
                .andExpect(content().string(containsString("id=\"assignment-records\"")))
                .andExpect(content().string(containsString("id=\"worker-records\"")));

        mvc.perform(get("/styles.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".app-shell")));

        mvc.perform(get("/app.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("const STORAGE_KEY")))
                .andExpect(content().string(containsString("loadManagerRecords")))
                .andExpect(content().string(containsString("loadWorkerRecords")));
    }
}
