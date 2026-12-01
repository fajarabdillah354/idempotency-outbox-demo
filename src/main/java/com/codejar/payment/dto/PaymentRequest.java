package com.codejar.payment.dto;

import java.math.BigDecimal;

public record PaymentRequest(String orderId, BigDecimal amount) {
}
