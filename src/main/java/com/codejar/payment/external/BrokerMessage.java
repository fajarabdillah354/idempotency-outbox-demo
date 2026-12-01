package com.codejar.payment.external;

public record BrokerMessage(String eventId, String eventType, String payload) {
}
