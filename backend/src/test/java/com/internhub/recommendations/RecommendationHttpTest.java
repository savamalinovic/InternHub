package com.internhub.recommendations;

import com.internhub.auth.AccountRepository;
import com.internhub.auth.Role;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import static com.internhub.recommendations.RecommendationModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.enabled=false", "spring.config.import=", "internhub.ai.enabled=false",
        "debug=false", "logging.level.root=WARN"})
class RecommendationHttpTest {
    private static final String PASSWORD = "Test-password-42";
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;
    @MockitoBean AccountRepository accounts;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean RecommendationService service;
    @MockitoBean AiScorer scorer;
    private HttpClient client;

    @BeforeEach void prepare() { client = browser(); }

    @Test void onlyStudentsCanReadOrGenerateTheirRecommendations() throws Exception {
        assertThat(request("GET", "/api/student/recommendations", null, null).statusCode()).isEqualTo(401);
        for (Role role : List.of(Role.COMPANY, Role.FACULTY)) {
            String token = login(role);
            assertThat(request("GET", "/api/student/recommendations", null, null).statusCode()).isEqualTo(403);
            assertThat(request("POST", "/api/student/recommendations", "{}", token).statusCode()).isEqualTo(403);
        }
        verifyNoInteractions(service);
    }

    @Test void studentIdentityComesFromTheSessionAndGenerationRequiresCsrf() throws Exception {
        String token = login(Role.STUDENT);
        Page page = new Page(Status.READY, List.of(), 1, 3, 0, 0, Instant.EPOCH, 1);
        when(service.current(42, 1, 3, "Java")).thenReturn(page);
        when(service.generate(42)).thenReturn(page);
        var result = request("GET", "/api/student/recommendations?page=1&size=3&q=Java&studentId=999", null, null);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(json.readTree(result.body()).get("status").asText()).isEqualTo("READY");
        assertThat(result.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(result.headers().firstValue("x-content-type-options").orElseThrow()).isEqualTo("nosniff");
        verify(service).current(42, 1, 3, "Java");
        assertThat(request("POST", "/api/student/recommendations", "{}", null).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/student/recommendations", "{\"studentId\":999}", token).statusCode()).isEqualTo(200);
        verify(service).generate(42);
    }

    @Test void quotaAndUnavailableErrorsExposeSafeCodesAndRetryTimingOnly() throws Exception {
        String token = login(Role.STUDENT);
        when(service.generate(42)).thenThrow(new RecommendationException(HttpStatus.TOO_MANY_REQUESTS,
                "AI_RATE_LIMITED", "Recommendations are busy. Try later.", 60));
        var limited = request("POST", "/api/student/recommendations", "{}", token);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValue("retry-after").orElseThrow()).isEqualTo("60");
        assertThat(json.readTree(limited.body()).get("code").asText()).isEqualTo("AI_RATE_LIMITED");
        when(service.current(anyLong(), anyInt(), any(), any())).thenThrow(
                new DataAccessResourceFailureException("jdbc:postgresql private password=secret"));
        var failed = request("GET", "/api/student/recommendations", null, null);
        assertThat(failed.statusCode()).isEqualTo(503);
        assertThat(failed.body()).doesNotContain("postgresql", "private", "password", "secret");
        assertThat(failed.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
    }

    @Test void malformedParametersAndGenerationConflictsRemainActionable() throws Exception {
        String token = login(Role.STUDENT);
        assertThat(request("GET", "/api/student/recommendations?page=bad", null, null).statusCode()).isEqualTo(400);
        doThrow(new RecommendationException(HttpStatus.CONFLICT,
                "CV_REQUIRED", "Save your CV first.")).when(service).generate(42);
        var missing = request("POST", "/api/student/recommendations", "{}", token);
        assertThat(missing.statusCode()).isEqualTo(409);
        assertThat(json.readTree(missing.body()).get("code").asText()).isEqualTo("CV_REQUIRED");
        doThrow(new RecommendationException(HttpStatus.CONFLICT,
                "GENERATION_IN_PROGRESS", "Try later.", 2)).when(service).generate(42);
        var busy = request("POST", "/api/student/recommendations", "{}", token);
        assertThat(busy.statusCode()).isEqualTo(409);
        assertThat(busy.headers().firstValue("retry-after").orElseThrow()).isEqualTo("2");
    }

    private String login(Role role) throws Exception {
        client = browser();
        var account = new AccountRepository.Account(42, "recommendation.test", passwords.encode(PASSWORD), role, true);
        when(accounts.findByUsername(account.username())).thenReturn(Optional.of(account));
        when(accounts.findById(42)).thenReturn(Optional.of(account));
        var result = request("POST", "/api/auth/login", json.writeValueAsString(Map.of("username", account.username(),
                "password", PASSWORD, "role", role.name())), csrf());
        assertThat(result.statusCode()).isEqualTo(200);
        return csrf();
    }
    private String csrf() throws Exception {
        return json.readTree(request("GET", "/api/auth/csrf", null, null).body()).get("token").asText();
    }
    private HttpResponse<String> request(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (token != null) request.header("X-CSRF-TOKEN", token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
    private static HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    }
}
