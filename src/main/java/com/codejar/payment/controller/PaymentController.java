package com.codejar.payment.controller;

import com.codejar.payment.dto.PaymentRequest;
import com.codejar.payment.dto.PaymentResponse;
import com.codejar.payment.service.PaymentService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** Versi bermasalah: tanpa idempotency key, tanpa outbox. */
    @PostMapping("/naive/payments")
    public PaymentResponse payNaive(@RequestBody PaymentRequest request,
                                    @RequestParam(defaultValue = "false") boolean crashBeforePublish) {
        return paymentService.payNaive(request, crashBeforePublish);
    }

    /** Versi aman: wajib kirim header Idempotency-Key. */
    @PostMapping("/payments")
    public PaymentResponse pay(@RequestHeader("Idempotency-Key") String idempotencyKey,
                               @RequestBody PaymentRequest request) {
        return paymentService.pay(idempotencyKey, request);
    }
}
