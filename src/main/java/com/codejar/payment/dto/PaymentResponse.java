package com.codejar.payment.dto;

import com.codejar.payment.entity.Payment;

import java.math.BigDecimal;

/**
 * @param replayed true kalau ini jawaban dari pembayaran yang SUDAH pernah
 *                 diproses (request ini adalah retry, jadi tidak di-charge lagi)
 */
public record PaymentResponse(Long paymentId, String orderId, BigDecimal amount, String status, boolean replayed) {

    public static PaymentResponse from(Payment payment, boolean replayed) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getStatus().name(),
                replayed);
    }
}
