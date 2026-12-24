package io.github.jakartaboot.core.health;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.inject.Inject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;

@WebServlet(name = "JakartaBootHealthServlet", urlPatterns = {"/health/live", "/health/ready"})
public class HealthCheckServlet extends HttpServlet {

    @Inject
    HealthCheckEvaluator evaluator;

    @Inject
    BootConfiguration config;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        BootConfiguration effectiveConfig = config != null ? config : new BootConfiguration();
        if (!isAccessAllowed(req, effectiveConfig)) {
            resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
            resp.setContentType("application/json");
            resp.setCharacterEncoding("UTF-8");
            resp.getWriter().write("{\"error\":\"Forbidden: health endpoint restricted\"}");
            return;
        }

        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");

        String path = req.getServletPath();
        HealthCheckEvaluator.HealthReport report = "/health/live".equals(path)
                ? evaluator.checkLiveness()
                : evaluator.checkReadiness();

        resp.setStatus(report.up() ? HttpServletResponse.SC_OK : HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        resp.getWriter().write(report.toJson());
    }

    static boolean isAccessAllowed(HttpServletRequest req, BootConfiguration config) {
        String rawRoles = config.getString("jakarta.health.security.roles", "");
        List<String> allowedRoles = Arrays.stream(rawRoles.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        boolean securityEnabled = config.getBoolean(
                "jakarta.health.security.enabled",
                config.isProductionProfile() || !allowedRoles.isEmpty()
        );

        if (!securityEnabled) {
            return true;
        }

        if (!allowedRoles.isEmpty()) {
            for (String role : allowedRoles) {
                if (req.isUserInRole(role)) {
                    return true;
                }
            }
            return false;
        }

        return isPrivateOrLoopbackAddress(req.getRemoteAddr());
    }

    static boolean isPrivateOrLoopbackAddress(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        try {
            InetAddress addr = InetAddress.getByName(remoteAddr);
            return addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress();
        } catch (Exception e) {
            return false;
        }
    }
}
