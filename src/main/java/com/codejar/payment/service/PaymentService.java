package com.codejar.payment.service;

import com.codejar.payment.dto.PaymentCompletedEvent;
import com.codejar.payment.dto.PaymentRequest;
import com.codejar.payment.dto.PaymentResponse;
import com.codejar.payment.entity.Payment;
import com.codejar.payment.external.BrokerMessage;
import com.codejar.payment.external.FakeMessageBroker;
import com.codejar.payment.external.FakePaymentGateway;
import com.codejar.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentWriter paymentWriter;
    private final FakePaymentGateway gateway;
    private final FakeMessageBroker broker;
    private final JsonHelper json;

    public PaymentService(PaymentRepository paymentRepository,
                          PaymentWriter paymentWriter,
                          FakePaymentGateway gateway,
                          FakeMessageBroker broker,
                          JsonHelper json) {
        this.paymentRepository = paymentRepository;
        this.paymentWriter = paymentWriter;
        this.gateway = gateway;
        this.broker = broker;
        this.json = json;
    }

    // =====================================================================
    // VERSI NAIVE (yang bermasalah)
    // =====================================================================

    /**
     * Masalah 1: tidak ada idempotency key.
     *            Request yang sama dikirim dua kali = customer di-charge dua kali.
     *
     * Masalah 2: simpan ke database dan kirim event adalah dua langkah terpisah.
     *            Kalau aplikasi mati di antaranya, pembayaran tercatat tapi
     *            event-nya hilang selamanya.
     *
     * @param crashBeforePublish true untuk pura-pura aplikasi mati sebelum kirim event
     */
    public PaymentResponse payNaive(PaymentRequest request, boolean crashBeforePublish) {
        gateway.charge(request.orderId(), request.amount());

        Payment payment = paymentWriter.saveCompleted(request.orderId(), request.amount());

        if (crashBeforePublish) {
            throw new SimulatedCrashException("Aplikasi crash sebelum sempat mengirim event");
        }

        PaymentCompletedEvent event =
                new PaymentCompletedEvent(payment.getId(), payment.getOrderId(), payment.getAmount());
        broker.publish(new BrokerMessage(UUID.randomUUID().toString(), "PaymentCompleted", json.toJson(event)));

        return PaymentResponse.from(payment, false);
    }

    // =====================================================================
    // VERSI AMAN: idempotency key + transactional outbox
    // =====================================================================

    public PaymentResponse pay(String idempotencyKey, PaymentRequest request) {

        // 1. Jalur cepat: key ini sudah pernah dipakai? Balikin hasil yang lama.
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            log.info("♻️ Key {} udah pernah diproses, nggak di-charge lagi", idempotencyKey);
            return PaymentResponse.from(existing.get(), true);
        }

        // 2. "Pesan" key-nya dulu SEBELUM charge.
        //    Pengecekan di langkah 1 saja tidak cukup: dua request yang datang
        //    barengan bisa sama-sama lolos. Di sini database yang jadi wasitnya.
        Payment reserved;
        try {
            reserved = paymentWriter.reserve(idempotencyKey, request.orderId(), request.amount());
        } catch (DataIntegrityViolationException e) {
            log.info("♻️ Key {} keduluan request lain, nggak di-charge lagi", idempotencyKey);
            Payment winner = paymentRepository.findByIdempotencyKey(idempotencyKey).orElseThrow();
            return PaymentResponse.from(winner, true);
        }

        // 3. Charge ke payment gateway. Sengaja DI LUAR transaksi database,
        //    supaya koneksi database tidak ditahan selama menunggu gateway.
        try {
            gateway.charge(request.orderId(), request.amount());
        } catch (RuntimeException e) {
            paymentWriter.release(reserved.getId()); // lepas key supaya bisa dicoba lagi
            throw e;
        }

        // 4. Tandai selesai + tulis event ke outbox, dalam satu transaksi.
        Payment completed = paymentWriter.completeWithOutbox(reserved.getId());
        return PaymentResponse.from(completed, false);
    }
}
