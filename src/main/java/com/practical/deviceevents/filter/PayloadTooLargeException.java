package com.practical.deviceevents.filter;

public class PayloadTooLargeException extends RuntimeException {

    public PayloadTooLargeException(long maxBytes) {
        super("Payload exceeds the maximum size of " + maxBytes + " bytes");
    }
}
