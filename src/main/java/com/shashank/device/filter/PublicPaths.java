package com.shashank.device.filter;

import com.shashank.device.common.RequestContext;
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
        String path = RequestContext.pathWithinApplication(request);
        return isUnder(path, "/actuator/health") || path.equals("/actuator/info");
    }

    static boolean isAdminOnly(HttpServletRequest request) {
        String path = RequestContext.pathWithinApplication(request);
        return isUnder(path, "/admin") || isUnder(path, "/actuator");
    }

    /** True for the prefix itself and anything below it, but not for e.g. "/administrator". */
    private static boolean isUnder(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
