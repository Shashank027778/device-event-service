package com.practical.deviceevents.filter;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Path rules shared by the filters.
 * <ul>
 *   <li>Public (no token, not audited): health and info probes, called constantly by orchestrators.</li>
 *   <li>Admin only: {@code /admin/**} and every other {@code /actuator/**} endpoint (metrics, prometheus).</li>
 * </ul>
 */
final class PublicPaths {

    private PublicPaths() {
    }

    static boolean isPublic(HttpServletRequest request) {
        String path = path(request);
        return path.equals("/actuator/health") || path.startsWith("/actuator/health/")
                || path.equals("/actuator/info");
    }

    static boolean isAdminOnly(HttpServletRequest request) {
        String path = path(request);
        return isUnder(path, "/admin") || isUnder(path, "/actuator");
    }

    private static boolean isUnder(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
