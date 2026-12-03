package com.shashank.device.filter;

public class PayloadTooLargeException extends RuntimeException {

    public PayloadTooLargeException(long maxBytes) {
        super("Payload exceeds the maximum size of " + maxBytes + " bytes");
    }
}
