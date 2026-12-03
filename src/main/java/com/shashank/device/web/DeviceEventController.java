package com.shashank.device.web;

import com.shashank.device.api.DeviceEventParser;
import com.shashank.device.api.DeviceEventRequest;
import com.shashank.device.api.UnsupportedPathException;
import com.shashank.device.common.RequestContext;
import com.shashank.device.service.DeviceEventService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Single POST entry point for every path. Authorization and auditing are handled
 * by servlet filters before/around this controller.
 */
@RestController
public class DeviceEventController {

    private static final Logger log = LoggerFactory.getLogger(DeviceEventController.class);
    private static final String STORED_EVENTS_METRIC = "device.events.stored";

    private final DeviceEventParser parser;
    private final DeviceEventService service;
    private final MeterRegistry meterRegistry;

    public DeviceEventController(DeviceEventParser parser, DeviceEventService service, MeterRegistry meterRegistry) {
        this.parser = parser;
        this.service = service;
        this.meterRegistry = meterRegistry;
    }

    @PostMapping(path = "/**", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> handle(HttpServletRequest request,
                                    @RequestBody(required = false) String body) {
        String path = RequestContext.pathWithinApplication(request);

        DeviceEventRequest event = parser.parse(body);
        Route route = Route.resolve(path).orElseThrow(() -> new UnsupportedPathException(path));

        store(event, body, path, route);
        return responseFor(route, event, body);
    }

    private void store(DeviceEventRequest event, String body, String path, Route route) {
        Long id = service.store(event, body, path).getId();
        log.info("Stored device event id={} deviceId={} route={}", id, event.deviceId(), route);
        // business metric: http.server.requests can't tell routes apart because everything maps to POST /**
        meterRegistry.counter(STORED_EVENTS_METRIC, "route", route.tag()).increment();
    }

    private static ResponseEntity<?> responseFor(Route route, DeviceEventRequest event, String body) {
        return switch (route) {
            case NO_CONTENT -> ResponseEntity.noContent().build();
            case ECHO -> ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
            case DEVICE -> ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("DeviceId", event.deviceId()));
        };
    }
}
