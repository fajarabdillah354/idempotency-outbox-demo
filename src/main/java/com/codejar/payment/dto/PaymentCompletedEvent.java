package com.codejar.payment.dto;

import java.math.BigDecimal;

/** Isi event yang dikirim ke service lain setelah pembayaran selesai. */
public record PaymentCompletedEvent(Long paymentId, String orderId, BigDecimal amount) {
}
