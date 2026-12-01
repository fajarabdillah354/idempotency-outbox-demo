package com.codejar.payment.messaging;

import com.codejar.payment.dto.PaymentCompletedEvent;
import com.codejar.payment.entity.ProcessedEvent;
import com.codejar.payment.entity.Receipt;
import com.codejar.payment.external.BrokerMessage;
import com.codejar.payment.repository.ProcessedEventRepository;
import com.codejar.payment.repository.ReceiptRepository;
import com.codejar.payment.service.JsonHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Penerima event "PaymentCompleted". Tugasnya bikin struk.
 *
 * Penerima ini IDEMPOTENT: event yang sama boleh datang berkali-kali,
 * struknya tetap cuma dibuat sekali.
 */
@Component
public class ReceiptConsumer {

    private static final Logger log = LoggerFactory.getLogger(ReceiptConsumer.class);

    private final ProcessedEventRepository processedEventRepository;
    private final ReceiptRepository receiptRepository;
    private final JsonHelper json;

    public ReceiptConsumer(ProcessedEventRepository processedEventRepository,
                           ReceiptRepository receiptRepository,
                           JsonHelper json) {
        this.processedEventRepository = processedEventRepository;
        this.receiptRepository = receiptRepository;
        this.json = json;
    }

    @Transactional
    public void onMessage(BrokerMessage message) {
        // 1. Sudah pernah diproses? Lewati.
        if (processedEventRepository.existsById(message.eventId())) {
            log.info("♻️ Event {} udah pernah diproses, dilewati", message.eventId());
            return;
        }

        // 2. Catat dulu bahwa event ini diproses...
        processedEventRepository.save(new ProcessedEvent(message.eventId()));

        // 3. ...lalu kerjakan. Dua-duanya dalam satu transaksi.
        PaymentCompletedEvent event = json.fromJson(message.payload(), PaymentCompletedEvent.class);
        receiptRepository.save(new Receipt(event.orderId(), event.amount()));
        log.info("🧾 Struk dibuat untuk order {}", event.orderId());
    }
}
