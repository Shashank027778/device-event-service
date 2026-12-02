package com.practical.deviceevents.api;

import java.util.List;

public class PayloadValidationException extends RuntimeException {

    private final List<String> errors;

    public PayloadValidationException(List<String> errors) {
        super("Payload validation failed: " + errors);
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
