package com.codejar.payment.dto;

/**
 * Kondisi sistem saat ini, buat ngecek hasil tiap skenario.
 *
 * @param gatewayCharges   berapa kali kartu customer di-charge
 * @param payments         jumlah baris di tabel payments
 * @param outboxPending    event di outbox yang belum terkirim
 * @param outboxSent       event di outbox yang sudah terkirim
 * @param brokerDeliveries berapa kali pesan sampai ke broker (bisa lebih dari jumlah event)
 * @param receipts         jumlah struk yang dibuat penerima event
 */
public record DemoState(
        int gatewayCharges,
        long payments,
        long outboxPending,
        long outboxSent,
        int brokerDeliveries,
        long receipts) {
}
