package com.practical.deviceevents.web;

/**
 * Maps the request path to the demo behaviour required by the spec.
 */
public enum Route {
    /** URL ends in /nocontent -> HTTP 204 */
    NO_CONTENT,
    /** URL is /echo -> HTTP 200 with the original payload */
    ECHO,
    /** URL is /device -> HTTP 200 with only the DeviceId field */
    DEVICE,
    /** anything else -> HTTP 400 */
    UNSUPPORTED;

    public static Route resolve(String path) {
        if (path.endsWith("/nocontent")) {
            return NO_CONTENT;
        }
        if (path.equals("/echo")) {
            return ECHO;
        }
        if (path.equals("/device")) {
            return DEVICE;
        }
        return UNSUPPORTED;
    }
}
