package com.ledger.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledger.gateway.client.AccountServiceClient; // IMPORT THIS
import com.ledger.gateway.domain.EventRecord;
import com.ledger.gateway.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class EventGatewayApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    // ADD THIS INJECTION:
    @Autowired
    private AccountServiceClient accountServiceClient;

    private MockRestServiceServer mockServer;

    @BeforeEach
    public void setUp() {
        eventRepository.deleteAll();
        mockServer = MockRestServiceServer.bindTo(restTemplate).build();
    }

    @Test
    public void testReceiveEvent_SuccessFlow() throws Exception {
        EventRecord record = EventRecord.builder()
                .eventId("evt-001")
                .accountId("acct-100")
                .type("CREDIT")
                .amount(new BigDecimal("500.00"))
                .currency("USD")
                .eventTimestamp(Instant.now())
                .build();

        mockServer.expect(requestTo("http://localhost:8082/accounts/acct-100/transactions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess());

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")
                        .content(objectMapper.writeValueAsString(record)))
                .andExpect(status().isCreated());

        mockServer.verify();
    }

    @Test
    public void testReceiveEvent_ResiliencyBackoffAndJitterFailure() throws Exception {
        EventRecord record = EventRecord.builder()
                .eventId("evt-retry-fail")
                .accountId("acct-500")
                .type("CREDIT")
                .amount(new BigDecimal("10.00"))
                .currency("USD")
                .eventTimestamp(Instant.now())
                .build();

        // 1. Tell MockRestServiceServer to expect 3 bad responses sequentially
        mockServer.expect(requestTo("http://localhost:8082/accounts/acct-500/transactions")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        mockServer.expect(requestTo("http://localhost:8082/accounts/acct-500/transactions")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        mockServer.expect(requestTo("http://localhost:8082/accounts/acct-500/transactions")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // 2. FIXED: Toggle the test bypass flag to TRUE so the loop executes immediately
        accountServiceClient.setBypassDelayForTest(true);

        try {
            mockMvc.perform(post("/events")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(record)))
                    .andExpect(status().isServiceUnavailable());

            // 3. Verify all 3 mock requests were executed completely
            mockServer.verify();
        } finally {
            // Clean up back to false for other test methods
            accountServiceClient.setBypassDelayForTest(false);
        }
    }

    @Test
    public void testReceiveEvent_IdempotencyDuplicateRequest() throws Exception {
        EventRecord record = EventRecord.builder()
                .eventId("evt-dup")
                .accountId("acct-200")
                .type("DEBIT")
                .amount(new BigDecimal("20.00"))
                .currency("USD")
                .eventTimestamp(Instant.now())
                .build();

        eventRepository.save(record);

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(record)))
                .andExpect(status().isOk());
    }

    @Test
    public void testReceiveEvent_ValidationErrorInvalidType() throws Exception {
        EventRecord record = EventRecord.builder()
                .eventId("evt-bad")
                .accountId("acct-200")
                .type("INVALID_TYPE")
                .amount(new BigDecimal("10.00"))
                .currency("USD")
                .eventTimestamp(Instant.now())
                .build();

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(record)))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void testGracefulDegradation_LocalReadFunctionality() throws Exception {
        EventRecord stored = EventRecord.builder()
                .eventId("evt-local")
                .accountId("acct-999")
                .type("CREDIT")
                .amount(new BigDecimal("100.00"))
                .currency("USD")
                .eventTimestamp(Instant.now())
                .build();
        eventRepository.save(stored);

        mockMvc.perform(get("/events/evt-local"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(100.00));
    }
}