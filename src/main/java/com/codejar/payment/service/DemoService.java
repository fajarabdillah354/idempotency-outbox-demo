package com.codejar.payment.service;

import com.codejar.payment.dto.DemoState;
import com.codejar.payment.external.FakeMessageBroker;
import com.codejar.payment.external.FakePaymentGateway;
import com.codejar.payment.messaging.OutboxRelay;
import com.codejar.payment.repository.OutboxEventRepository;
import com.codejar.payment.repository.PaymentRepository;
import com.codejar.payment.repository.ProcessedEventRepository;
import com.codejar.payment.repository.ReceiptRepository;
import org.springframework.stereotype.Service;

/** Alat bantu demo: lihat kondisi sistem dan kosongkan semuanya. */
@Service
public class DemoService {

    private final PaymentRepository paymentRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ReceiptRepository receiptRepository;
    private final FakePaymentGateway gateway;
    private final FakeMessageBroker broker;
    private final OutboxRelay outboxRelay;

    public DemoService(PaymentRepository paymentRepository,
                       OutboxEventRepository outboxEventRepository,
                       ProcessedEventRepository processedEventRepository,
                       ReceiptRepository receiptRepository,
                       FakePaymentGateway gateway,
                       FakeMessageBroker broker,
                       OutboxRelay outboxRelay) {
        this.paymentRepository = paymentRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.processedEventRepository = processedEventRepository;
        this.receiptRepository = receiptRepository;
        this.gateway = gateway;
        this.broker = broker;
        this.outboxRelay = outboxRelay;
    }

    public DemoState state() {
        return new DemoState(
                gateway.getChargeCount(),
                paymentRepository.count(),
                outboxEventRepository.countBySentAtIsNull(),
                outboxEventRepository.countBySentAtIsNotNull(),
                broker.getDeliveryCount(),
                receiptRepository.count());
    }

    public void reset() {
        receiptRepository.deleteAllInBatch();
        processedEventRepository.deleteAllInBatch();
        outboxEventRepository.deleteAllInBatch();
        paymentRepository.deleteAllInBatch();
        gateway.reset();
        broker.reset();
        outboxRelay.reset();
    }
}
