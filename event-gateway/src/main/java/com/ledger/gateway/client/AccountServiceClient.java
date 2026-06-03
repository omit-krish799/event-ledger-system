package com.ledger.gateway.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import java.util.Map;
import java.util.Random;

@Component
public class AccountServiceClient {
    private static final Logger log = LoggerFactory.getLogger(AccountServiceClient.class);
    private final RestTemplate restTemplate;
    private final String accountServiceUrl = "http://localhost:8082/accounts";

    // CHANGED: Made private for proper encapsulation
    private boolean bypassDelayForTest = false;

    public AccountServiceClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // ADD THIS PUBLIC SETTER: Allows your test class in com.ledger.gateway to change the flag safely
    public void setBypassDelayForTest(boolean bypassDelayForTest) {
        this.bypassDelayForTest = bypassDelayForTest;
    }

    public void forwardTransaction(String accountId, Map<String, Object> transactionPayload) {
        String url = accountServiceUrl + "/" + accountId + "/transactions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        String traceId = MDC.get("traceId");
        if (traceId != null) {
            headers.set("traceparent", "00-" + traceId + "-00f067aa0ba902b7-01");
        }

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(transactionPayload, headers);

        int maxAttempts = 3;
        int baseDelayMs = 150;
        Random random = new Random();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                restTemplate.postForEntity(url, entity, Void.class);
                return;
            } catch (ResourceAccessException | RestClientResponseException e) {
                log.warn("Downstream call failed on attempt {}/{}. Reason: {}", attempt, maxAttempts, e.getMessage());
                if (attempt == maxAttempts) {
                    throw new DownstreamServiceUnavailableException("Account Service is unreachable.");
                }

                if (!bypassDelayForTest) {
                    int delay = (int) (baseDelayMs * Math.pow(2, attempt));
                    int jitter = random.nextInt(Math.max(1, delay / 2));
                    try {
                        Thread.sleep(delay + jitter);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new DownstreamServiceUnavailableException("Execution interrupted during retry backoff.");
                    }
                }
            }
        }
    }
}