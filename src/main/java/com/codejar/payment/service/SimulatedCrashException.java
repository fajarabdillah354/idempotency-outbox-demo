package com.codejar.payment.service;

/** Dipakai untuk pura-pura "aplikasi mati di tengah jalan". */
public class SimulatedCrashException extends RuntimeException {

    public SimulatedCrashException(String message) {
        super(message);
    }
}
