package com.codejar.payment.entity;

public enum PaymentStatus {
    /** Key sudah "dipesan", tapi pembayarannya masih diproses. */
    PENDING,
    /** Pembayaran selesai. */
    COMPLETED
}
