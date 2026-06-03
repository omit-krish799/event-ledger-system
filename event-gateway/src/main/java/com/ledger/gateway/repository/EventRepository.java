package com.ledger.gateway.repository;

import com.ledger.gateway.domain.EventRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EventRepository extends JpaRepository<EventRecord, String> {
    List<EventRecord> findByAccountIdOrderByEventTimestampAsc(String accountId); // [cite: 46, 87]
}