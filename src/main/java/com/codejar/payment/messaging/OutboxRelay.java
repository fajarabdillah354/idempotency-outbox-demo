package com.codejar.payment.messaging;

import com.codejar.payment.entity.OutboxEvent;
import com.codejar.payment.external.BrokerMessage;
import com.codejar.payment.external.FakeMessageBroker;
import com.codejar.payment.repository.OutboxEventRepository;
import com.codejar.payment.service.SimulatedCrashException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * "Kurir" outbox. Membaca event yang belum terkirim, mengirimkannya ke broker,
 * lalu menandainya sebagai terkirim.
 *
 * Ini versi sederhana untuk belajar. Di production, pertimbangkan Spring Modulith
 * (Event Publication Registry) atau Debezium, dan pastikan cuma satu instance
 * kurir yang jalan (misalnya pakai ShedLock).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outboxEventRepository;
    private final FakeMessageBroker broker;

    /** Saklar demo: kalau true, kurir "crash" tepat setelah mengirim satu event. */
    private final AtomicBoolean crashAfterNextSend = new AtomicBoolean(false);

    public OutboxRelay(OutboxEventRepository outboxEventRepository, FakeMessageBroker broker) {
        this.outboxEventRepository = outboxEventRepository;
        this.broker = broker;
    }

    /**
     * Mengirim semua event yang belum terkirim.
     *
     * @return jumlah event yang berhasil dikirim dan ditandai
     */
    public int publishPending() {
        List<OutboxEvent> pending = outboxEventRepository.findTop50BySentAtIsNullOrderByIdAsc();
        int sent = 0;

        for (OutboxEvent event : pending) {
            // 1. Kirim ke broker
            broker.publish(new BrokerMessage(event.getEventId(), event.getEventType(), event.getPayload()));

            // (Simulasi) kurir mati di sini: event SUDAH terkirim, tapi BELUM ditandai.
            // Di putaran berikutnya event yang sama akan terkirim lagi.
            // Inilah kenapa penerima harus idempotent.
            if (crashAfterNextSend.getAndSet(false)) {
                throw new SimulatedCrashException("Kurir crash setelah mengirim event " + event.getEventId());
            }

            // 2. Tandai sudah terkirim
            event.markSent();
            outboxEventRepository.save(event);
            sent++;
        }

        if (sent > 0) {
            log.info("📮 Kurir selesai, {} event terkirim", sent);
        }
        return sent;
    }

    public void crashAfterNextSend() {
        crashAfterNextSend.set(true);
    }

    public void reset() {
        crashAfterNextSend.set(false);
    }
}
