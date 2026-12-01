package com.codejar.payment.service;

import com.codejar.payment.dto.PaymentCompletedEvent;
import com.codejar.payment.entity.OutboxEvent;
import com.codejar.payment.entity.Payment;
import com.codejar.payment.entity.PaymentStatus;
import com.codejar.payment.repository.OutboxEventRepository;
import com.codejar.payment.repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Semua penulisan ke database yang butuh transaksi ada di sini.
 *
 * Kenapa dipisah dari PaymentService? Supaya tiap method di sini dipanggil
 * dari bean lain, jadi @Transactional-nya beneran jalan (lewat proxy), dan
 * supaya panggilan ke payment gateway TIDAK terjadi di dalam transaksi database.
 */
@Service
public class PaymentWriter {

    private final PaymentRepository paymentRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final JsonHelper json;

    public PaymentWriter(PaymentRepository paymentRepository,
                         OutboxEventRepository outboxEventRepository,
                         JsonHelper json) {
        this.paymentRepository = paymentRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.json = json;
    }

    /**
     * "Pesan" idempotency key dengan menyimpan pembayaran berstatus PENDING.
     * Kalau key-nya sudah dipakai, database menolak (unique constraint) dan
     * method ini melempar DataIntegrityViolationException.
     */
    @Transactional
    public Payment reserve(String idempotencyKey, String orderId, BigDecimal amount) {
        Payment payment = new Payment(idempotencyKey, orderId, amount, PaymentStatus.PENDING);
        // saveAndFlush supaya INSERT langsung dikirim ke database sekarang,
        // jadi pelanggaran unique constraint ketahuan di sini juga.
        return paymentRepository.saveAndFlush(payment);
    }

    /** Lepas key yang sudah dipesan, dipakai kalau charge ke gateway gagal. */
    @Transactional
    public void release(Long paymentId) {
        paymentRepository.deleteById(paymentId);
    }

    /**
     * TRANSACTIONAL OUTBOX.
     * Status pembayaran dan event-nya disimpan dalam SATU transaksi:
     * dua-duanya tersimpan, atau dua-duanya batal.
     */
    @Transactional
    public Payment completeWithOutbox(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        payment.markCompleted();

        PaymentCompletedEvent event =
                new PaymentCompletedEvent(payment.getId(), payment.getOrderId(), payment.getAmount());
        outboxEventRepository.save(new OutboxEvent("PaymentCompleted", json.toJson(event)));

        return payment;
    }

    /** Versi naive: langsung simpan pembayaran selesai, tanpa key dan tanpa outbox. */
    @Transactional
    public Payment saveCompleted(String orderId, BigDecimal amount) {
        return paymentRepository.save(new Payment(null, orderId, amount, PaymentStatus.COMPLETED));
    }
}
