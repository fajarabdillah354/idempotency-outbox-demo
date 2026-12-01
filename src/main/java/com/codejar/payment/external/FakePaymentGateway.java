package com.codejar.payment.external;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Payment gateway pura-pura. Tidak memanggil siapa-siapa, cuma menghitung
 * berapa kali kartu customer di-charge supaya kita bisa lihat ada dobel atau tidak.
 */
@Component
public class FakePaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(FakePaymentGateway.class);

    private final AtomicInteger chargeCount = new AtomicInteger();

    public void charge(String orderId, BigDecimal amount) {
        simulateNetworkDelay();
        int total = chargeCount.incrementAndGet();
        log.info("💳 CHARGE order={} amount={} (total charge sejauh ini: {})", orderId, amount, total);
    }

    public int getChargeCount() {
        return chargeCount.get();
    }

    public void reset() {
        chargeCount.set(0);
    }

    private void simulateNetworkDelay() {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
