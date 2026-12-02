package com.practical.deviceevents.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Parses the raw request body and applies mandatory-field validation.
 * The raw body is kept by the caller so /echo can return it byte-for-byte.
 */
@Component
public class DeviceEventParser {

    private final ObjectMapper objectMapper;
    private final Validator validator;

    public DeviceEventParser(ObjectMapper objectMapper, Validator validator) {
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    public DeviceEventRequest parse(String body) {
        if (body == null || body.isBlank()) {
            throw new PayloadValidationException(List.of("Request body is required"));
        }

        DeviceEventRequest event;
        try {
            event = objectMapper.readValue(body, DeviceEventRequest.class);
        } catch (MismatchedInputException e) {
            String field = e.getPath().isEmpty() ? null : e.getPath().get(0).getFieldName();
            throw new PayloadValidationException(List.of(field != null
                    ? field + " has an invalid type or format"
                    : "Payload must be a JSON object"));
        } catch (JsonProcessingException e) {
            throw new PayloadValidationException(List.of("Malformed JSON payload"));
        }
        if (event == null) {
            throw new PayloadValidationException(List.of("Payload must be a JSON object"));
        }

        Set<String> errors = new TreeSet<>();
        for (ConstraintViolation<DeviceEventRequest> violation : validator.validate(event)) {
            errors.add(violation.getMessage());
        }
        if (!errors.isEmpty()) {
            throw new PayloadValidationException(List.copyOf(errors));
        }
        return event;
    }
}
