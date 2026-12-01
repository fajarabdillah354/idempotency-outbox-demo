package com.codejar.payment.external;

import com.codejar.payment.messaging.ReceiptConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Message broker pura-pura (anggap saja ini Kafka).
 * Setiap pesan yang masuk langsung diteruskan ke penerimanya.
 */
@Component
public class FakeMessageBroker {

    private static final Logger log = LoggerFactory.getLogger(FakeMessageBroker.class);

    private final ReceiptConsumer receiptConsumer;
    private final AtomicInteger deliveryCount = new AtomicInteger();

    public FakeMessageBroker(ReceiptConsumer receiptConsumer) {
        this.receiptConsumer = receiptConsumer;
    }

    public void publish(BrokerMessage message) {
        deliveryCount.incrementAndGet();
        log.info("📨 BROKER nerima event {} ({})", message.eventId(), message.eventType());
        receiptConsumer.onMessage(message);
    }

    public int getDeliveryCount() {
        return deliveryCount.get();
    }

    public void reset() {
        deliveryCount.set(0);
    }
}
