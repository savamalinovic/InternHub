package com.internhub.company;

import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

final class PortalSecurity {
    static final String CLIENT = "backendClient";
    static final String CSRF = "portalCsrf";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SESSION_TIMEOUT_SECONDS = sessionTimeout();
    private static int sessionTimeout() {
        Properties properties = new Properties();
        try (InputStream stream = PortalSecurity.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (stream == null) throw new IOException("Missing configuration");
            properties.load(stream);
            int seconds = Integer.parseInt(properties.getProperty("portal.session-timeout-seconds", "1800").trim());
            if (seconds <= 0) throw new IllegalArgumentException("Session timeout must be positive");
            return seconds;
        } catch (IOException | IllegalArgumentException ex) { throw new IllegalStateException("Invalid session timeout configuration", ex); }
    }
    static String token(HttpSession session) {
        session.setMaxInactiveInterval(SESSION_TIMEOUT_SECONDS);
        synchronized (session) {
            String token = (String) session.getAttribute(CSRF);
            if (token == null) { byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes); token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); session.setAttribute(CSRF, token); }
            return token;
        }
    }
    static boolean valid(HttpSession session, String supplied) {
        if (session == null || supplied == null || supplied.length() > 128) return false;
        Object expected = session.getAttribute(CSRF);
        return expected instanceof String && MessageDigest.isEqual(((String) expected).getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
    }
}
