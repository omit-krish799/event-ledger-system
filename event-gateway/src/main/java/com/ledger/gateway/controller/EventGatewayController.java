package com.ledger.gateway.controller;

import com.ledger.gateway.domain.EventRecord;
import com.ledger.gateway.repository.EventRepository;
import com.ledger.gateway.client.AccountServiceClient;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/events")
public class EventGatewayController {
    private static final Logger log = LoggerFactory.getLogger(EventGatewayController.class);
    private final EventRepository eventRepository;
    private final AccountServiceClient accountServiceClient;

    public EventGatewayController(EventRepository eventRepository, AccountServiceClient accountServiceClient) {
        this.eventRepository = eventRepository;
        this.accountServiceClient = accountServiceClient;
    }

    @PostMapping
    public ResponseEntity<?> receiveEvent(@Valid @RequestBody EventRecord event) {
        log.info("Received event tracking request for execution ID: {}", event.getEventId());

        Optional<EventRecord> existingEvent = eventRepository.findById(event.getEventId());
        if (existingEvent.isPresent()) {
            log.info("Duplicate event detected for ID: {}. Returning original state record.", event.getEventId());
            return ResponseEntity.status(HttpStatus.OK).body(existingEvent.get()); // [cite: 86]
        }

        EventRecord saved = eventRepository.save(event);

        Map<String, Object> downstreamPayload = new HashMap<>();
        downstreamPayload.put("eventId", saved.getEventId());
        downstreamPayload.put("type", saved.getType());
        downstreamPayload.put("amount", saved.getAmount());
        downstreamPayload.put("eventTimestamp", saved.getEventTimestamp().toString());

        accountServiceClient.forwardTransaction(saved.getAccountId(), downstreamPayload);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/{id}")
    public ResponseEntity<EventRecord> getEventById(@PathVariable String id) {
        return eventRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<List<EventRecord>> getEventsByAccount(@RequestParam("account") String accountId) {
        return ResponseEntity.ok(eventRepository.findByAccountIdOrderByEventTimestampAsc(accountId));
    }
}