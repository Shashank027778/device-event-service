package com.shashank.device.web;

import java.util.Optional;

/**
 * The supported request paths and the response each one produces (per the spec).
 * Any other path has no route and is answered with HTTP 400.
 */
public enum Route {
    /** URL ends in /nocontent -> HTTP 204 */
    NO_CONTENT,
    /** URL is /echo -> HTTP 200 with the original payload */
    ECHO,
    /** URL is /device -> HTTP 200 with only the DeviceId field */
    DEVICE;

    public static Optional<Route> resolve(String path) {
        if (path.endsWith("/nocontent")) {
            return Optional.of(NO_CONTENT);
        }
        if (path.equals("/echo")) {
            return Optional.of(ECHO);
        }
        if (path.equals("/device")) {
            return Optional.of(DEVICE);
        }
        return Optional.empty();
    }

    /** Lower-case name used as a metric tag, e.g. "no_content". */
    public String tag() {
        return name().toLowerCase();
    }
}
