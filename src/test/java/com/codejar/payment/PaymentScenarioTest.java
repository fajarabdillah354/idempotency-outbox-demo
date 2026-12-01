package com.codejar.payment;

import com.codejar.payment.dto.DemoState;
import com.codejar.payment.dto.PaymentRequest;
import com.codejar.payment.dto.PaymentResponse;
import com.codejar.payment.messaging.OutboxRelay;
import com.codejar.payment.service.DemoService;
import com.codejar.payment.service.PaymentService;
import com.codejar.payment.service.SimulatedCrashException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tiap test di sini adalah satu skenario dari README.
 * Kurir outbox dimatikan (scheduled=false) supaya bisa dijalankan manual
 * dan hasil test-nya pasti.
 */
@SpringBootTest(properties = "demo.relay.scheduled=false")
class PaymentScenarioTest {

    private static final PaymentRequest REQUEST = new PaymentRequest("ORD-001", new BigDecimal("150000"));

    @Autowired
    PaymentService paymentService;

    @Autowired
    DemoService demoService;

    @Autowired
    OutboxRelay outboxRelay;

    @BeforeEach
    void bersihkan() {
        demoService.reset();
    }

    // ---------------------------------------------------------------
    // Skenario A: retry
    // ---------------------------------------------------------------

    @Test
    void naive_retryBikinCustomerKeChargeDuaKali() {
        paymentService.payNaive(REQUEST, false);
        paymentService.payNaive(REQUEST, false); // retry

        assertThat(demoService.state().gatewayCharges()).isEqualTo(2);
    }

    @Test
    void idempotencyKey_retryTidakDiChargeLagi() {
        PaymentResponse pertama = paymentService.pay("key-123", REQUEST);
        PaymentResponse retry = paymentService.pay("key-123", REQUEST);

        assertThat(demoService.state().gatewayCharges()).isEqualTo(1);
        assertThat(pertama.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();
        assertThat(retry.paymentId()).isEqualTo(pertama.paymentId());
    }

    @Test
    void idempotencyKey_limaRequestBarenganTetapSatuCharge() throws Exception {
        int jumlahRequest = 5;
        ExecutorService pool = Executors.newFixedThreadPool(jumlahRequest);
        CountDownLatch mulai = new CountDownLatch(1);

        List<Future<PaymentResponse>> futures = new ArrayList<>();
        for (int i = 0; i < jumlahRequest; i++) {
            futures.add(pool.submit(() -> {
                mulai.await(); // semua thread nunggu di sini, lalu jalan barengan
                return paymentService.pay("key-barengan", REQUEST);
            }));
        }
        mulai.countDown();

        List<PaymentResponse> responses = new ArrayList<>();
        for (Future<PaymentResponse> future : futures) {
            responses.add(future.get(10, TimeUnit.SECONDS));
        }
        pool.shutdown();

        DemoState state = demoService.state();
        assertThat(state.gatewayCharges()).isEqualTo(1);
        assertThat(state.payments()).isEqualTo(1);
        assertThat(responses).filteredOn(r -> !r.replayed()).hasSize(1);
    }

    // ---------------------------------------------------------------
    // Skenario B: aplikasi mati sebelum kirim event
    // ---------------------------------------------------------------

    @Test
    void naive_crashSebelumKirimEvent_eventHilangSelamanya() {
        assertThatThrownBy(() -> paymentService.payNaive(REQUEST, true))
                .isInstanceOf(SimulatedCrashException.class);

        outboxRelay.publishPending(); // kurir jalan pun percuma, tidak ada yang dicatat

        DemoState state = demoService.state();
        assertThat(state.payments()).isEqualTo(1); // pembayaran tercatat...
        assertThat(state.receipts()).isZero();     // ...tapi struk tidak pernah dibuat
    }

    @Test
    void outbox_eventTersimpanBarengPembayaranLaluDikirimKurir() {
        paymentService.pay("key-456", REQUEST);

        // Sebelum kurir jalan: event menunggu di outbox
        DemoState sebelum = demoService.state();
        assertThat(sebelum.outboxPending()).isEqualTo(1);
        assertThat(sebelum.receipts()).isZero();

        outboxRelay.publishPending();

        DemoState sesudah = demoService.state();
        assertThat(sesudah.outboxPending()).isZero();
        assertThat(sesudah.outboxSent()).isEqualTo(1);
        assertThat(sesudah.receipts()).isEqualTo(1);
    }

    // ---------------------------------------------------------------
    // Skenario C: event terkirim dua kali
    // ---------------------------------------------------------------

    @Test
    void outbox_eventTerkirimDuaKali_strukTetapSatu() {
        paymentService.pay("key-789", REQUEST);

        // Kurir berhasil mengirim, tapi mati sebelum menandai "terkirim"
        outboxRelay.crashAfterNextSend();
        assertThatThrownBy(() -> outboxRelay.publishPending())
                .isInstanceOf(SimulatedCrashException.class);
        assertThat(demoService.state().outboxPending()).isEqualTo(1);

        // Kurir nyala lagi dan mengirim ulang event yang sama
        outboxRelay.publishPending();

        DemoState state = demoService.state();
        assertThat(state.brokerDeliveries()).isEqualTo(2); // sampai dua kali
        assertThat(state.receipts()).isEqualTo(1);         // tapi struk tetap satu
        assertThat(state.outboxPending()).isZero();
    }
}
