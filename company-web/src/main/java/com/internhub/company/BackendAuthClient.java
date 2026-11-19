package com.internhub.company;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.io.InputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;

/** One instance and cookie store belong to one portal session. */
public final class BackendAuthClient {
    private final URI base;
    private final Duration timeout;
    private final Duration documentTimeout;
    private final HttpClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    private BackendAuthClient(URI base, Duration timeout, Duration documentTimeout) {
        this.base = base;
        this.timeout = timeout;
        this.documentTimeout = documentTimeout;
        this.client = HttpClient.newBuilder().connectTimeout(timeout)
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    }
    public static BackendAuthClient create() throws ServletException {
        Properties properties = new Properties();
        try (InputStream stream = BackendAuthClient.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (stream == null) throw new IOException("Missing configuration");
            properties.load(stream);
            URI base = URI.create(properties.getProperty("backend.base-url", "http://host.docker.internal:8080").trim().replaceAll("/+$", ""));
            long seconds = Long.parseLong(properties.getProperty("backend.timeout-seconds", "3").trim());
            long documentSeconds = Long.parseLong(properties.getProperty("backend.document-timeout-seconds", "30").trim());
            if (documentSeconds <= 0) throw new IllegalArgumentException("Invalid document timeout");
            if (!("http".equals(base.getScheme()) || "https".equals(base.getScheme())) || base.getHost() == null || seconds <= 0)
                throw new IllegalArgumentException("Invalid backend configuration");
            return new BackendAuthClient(base, Duration.ofSeconds(seconds), Duration.ofSeconds(documentSeconds));
        } catch (IOException | IllegalArgumentException ex) { throw new ServletException("Invalid backend configuration", ex); }
    }
    private HttpRequest.Builder request(String path) { return HttpRequest.newBuilder(base.resolve(path)).timeout(timeout); }
    private HttpResponse<String> send(HttpRequest request) throws IOException {
        try { return client.send(request, HttpResponse.BodyHandlers.ofString()); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IOException("Backend request interrupted", ex); }
    }
    private JsonNode csrf() throws IOException {
        HttpResponse<String> response = send(request("/api/auth/csrf").GET().build());
        if (response.statusCode() != 200) throw new BackendException(response.statusCode());
        JsonNode json = mapper.readTree(response.body());
        if (json == null || !json.path("token").isTextual() || !json.path("headerName").isTextual()) throw new IOException("Invalid CSRF response");
        return json;
    }
    public boolean login(String username, String password) throws IOException {
        JsonNode csrf = csrf();
        String body = mapper.writeValueAsString(Map.of("username", username, "password", password, "role", "COMPANY"));
        HttpResponse<String> response = send(request("/api/auth/login").header("Content-Type", "application/json")
                .header(csrf.path("headerName").asText(), csrf.path("token").asText())
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
        if (response.statusCode() == 401 || response.statusCode() == 400) return false;
        if (response.statusCode() != 200) throw new IOException("Login service unavailable");
        return true;
    }
    /** Returns null for an expired or revoked backend session. */
    public JsonNode me() throws IOException {
        HttpResponse<String> response = send(request("/api/auth/me").GET().build());
        if (response.statusCode() == 401 || response.statusCode() == 403) return null;
        if (response.statusCode() != 200) throw new IOException("Authentication service unavailable");
        JsonNode user = mapper.readTree(response.body());
        if (user == null || !user.path("username").isTextual() || !user.path("role").isTextual()) throw new IOException("Invalid user response");
        return user;
    }
    public void logout() throws IOException {
        JsonNode csrf = csrf();
        HttpResponse<String> response = send(request("/api/auth/logout").header(csrf.path("headerName").asText(), csrf.path("token").asText()).POST(HttpRequest.BodyPublishers.noBody()).build());
        if (response.statusCode() != 204 && response.statusCode() != 401) throw new IOException("Logout service unavailable");
    }
    public record Result(int status, JsonNode body) { }
    public static final class BackendException extends IOException {
        final int status;
        BackendException(int status) { super("Backend request failed"); this.status = status; }
    }
    private Result result(HttpResponse<String> response) throws IOException {
        String body = response.body();
        JsonNode json = null;
        if (body != null && !body.isBlank()) {
            try { json = mapper.readTree(body); } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                if (response.statusCode() >= 200 && response.statusCode() < 300) throw ex;
            }
        }
        return new Result(response.statusCode(), json);
    }
    public record BinaryResult(int status, byte[] body, String contentType) { }
    public BinaryResult getBinary(String path) throws IOException {
        try {
            HttpResponse<byte[]> response = client.send(HttpRequest.newBuilder(base.resolve(path)).timeout(documentTimeout).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            return new BinaryResult(response.statusCode(), response.body(), response.headers().firstValue("Content-Type").orElse(""));
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IOException("Backend request interrupted", ex); }
    }
    public Result get(String path) throws IOException { return result(send(request(path).GET().build())); }
    public Result mutate(String method, String path, Object data) throws IOException {
        JsonNode token = csrf();
        HttpRequest.Builder builder = request(path).header(token.path("headerName").asText(), token.path("token").asText());
        HttpRequest.BodyPublisher body = data == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(data));
        if (data != null) builder.header("Content-Type", "application/json");
        return result(send(builder.method(method, body).build()));
    }
}
