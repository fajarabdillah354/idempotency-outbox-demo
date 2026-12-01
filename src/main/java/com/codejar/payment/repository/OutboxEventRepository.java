package com.codejar.payment.repository;

import com.codejar.payment.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /** Ambil event yang belum terkirim, dari yang paling lama. */
    List<OutboxEvent> findTop50BySentAtIsNullOrderByIdAsc();

    long countBySentAtIsNull();

    long countBySentAtIsNotNull();
}
