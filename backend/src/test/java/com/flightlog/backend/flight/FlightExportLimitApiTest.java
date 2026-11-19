package com.flightlog.backend.flight;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=limited-export-admin",
        "flightlog.bootstrap-admin.password=StrongExportPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flight-export-limit-api;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@Import(FlightExportLimitApiTest.LimitConfiguration.class)
class FlightExportLimitApiTest {
    private static final String XLSX_MEDIA =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void compressedOutputLimitIsReturnedAsTheDocumentedBadRequest() throws Exception {
        String login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "limited-export-admin", "password", "StrongExportPassword123!"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(login).path("token").asText();

        mockMvc.perform(get("/api/flight-transfers/export").param("format", "xlsx")
                        .header("Accept", XLSX_MEDIA).header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Flight export exceeds the file size limit"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class LimitConfiguration {
        @Bean
        @Primary
        FlightTransferService limitedFlightTransferService(FlightRepository repository) {
            return new FlightTransferService(repository, new FlightExportLimits.Budget(
                    1, FlightExportLimits.MAX_EXPANDED_BYTES,
                    FlightExportLimits.MAX_ZIP_ENTRIES, FlightExportLimits.MAX_WORKSHEET_ROWS));
        }
    }
}
