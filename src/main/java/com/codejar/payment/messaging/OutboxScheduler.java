package com.codejar.payment.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Menjalankan kurir outbox secara berkala.
 * Bisa dimatikan lewat demo.relay.scheduled=false (dipakai di test).
 */
@Component
@ConditionalOnProperty(name = "demo.relay.scheduled", havingValue = "true", matchIfMissing = true)
public class OutboxScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxScheduler.class);

    private final OutboxRelay outboxRelay;

    public OutboxScheduler(OutboxRelay outboxRelay) {
        this.outboxRelay = outboxRelay;
    }

    @Scheduled(fixedDelayString = "${demo.relay.delay-ms:3000}")
    public void run() {
        try {
            outboxRelay.publishPending();
        } catch (RuntimeException e) {
            // Kurir gagal di putaran ini. Tidak apa-apa: event-nya masih ada
            // di outbox dan akan dicoba lagi di putaran berikutnya.
            log.warn("⚠️ Kurir gagal: {}. Dicoba lagi di putaran berikutnya.", e.getMessage());
        }
    }
}
