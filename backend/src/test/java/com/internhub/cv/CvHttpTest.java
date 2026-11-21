package com.internhub.cv;

import com.internhub.auth.AccountRepository;
import com.internhub.auth.Role;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import static com.internhub.cv.CvModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.enabled=false", "spring.config.import=", "debug=false", "logging.level.root=WARN"})
class CvHttpTest {
    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;
    @Autowired private PasswordEncoder passwords;
    @MockitoBean private AccountRepository accounts;
    @MockitoBean private JdbcTemplate jdbc;
    @MockitoBean private CvService service;
    private HttpClient client;
    @BeforeEach
    void prepare() { client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build(); }
    @Test
    void studentRoutesUsePrincipalRequireCsrfAndSendPrivateSafeContent() throws Exception {
        String token = login(Role.STUDENT);
        when(service.own(42)).thenReturn(cv());
        var response = request("GET", "/api/student/cv", null, null);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("cache-control").orElseThrow()).isEqualTo("no-store");
        verify(service).own(42);
        assertThat(request("PUT", "/api/student/cv", "{}", null).statusCode()).isEqualTo(403);
        when(service.save(eq(42L), any())).thenReturn(cv());
        assertThat(request("PUT", "/api/student/cv", "{}", token).statusCode()).isEqualTo(200);
        when(service.ownPhoto(42)).thenReturn(new Photo(new byte[] {1, 2, 3}, "image/png"));
        var photo = request("GET", "/api/student/cv/photo", null, null);
        assertThat(photo.statusCode()).isEqualTo(200);
        assertThat(photo.headers().firstValue("content-type").orElseThrow()).isEqualTo("image/png");
        assertThat(photo.headers().firstValue("x-content-type-options").orElseThrow()).isEqualTo("nosniff");
        assertThat(photo.body()).containsExactly(1, 2, 3);
        assertThat(request("GET", "/api/company/internships/1/candidates", null, null).statusCode()).isEqualTo(403);
    }
    @Test
    void facultyAndAnonymousCannotReadCvOrPhotoNamespaces() throws Exception {
        assertThat(request("GET", "/api/student/cv", null, null).statusCode()).isEqualTo(401);
        login(Role.FACULTY);
        for (String path : List.of("/api/student/cv", "/api/student/cv/photo", "/api/student/cv.pdf", "/api/company/applications/8/cv", "/api/company/applications/8/cv/photo", "/api/company/applications/8/cv.pdf"))
            assertThat(request("GET", path, null, null).statusCode()).isEqualTo(403);
        verifyNoInteractions(service);
    }
    @Test
    void companyRoutesPassAccountAndApplicationAndMaskDatabaseErrors() throws Exception {
        login(Role.COMPANY);
        when(service.forApplication(42, 8)).thenReturn(cv());
        assertThat(request("GET", "/api/company/applications/8/cv", null, null).statusCode()).isEqualTo(200);
        verify(service).forApplication(42, 8);
        when(service.photoForApplication(42, 8)).thenThrow(CvException.missing());
        assertThat(request("GET", "/api/company/applications/8/cv/photo", null, null).statusCode()).isEqualTo(404);
        when(service.forApplication(42, 8)).thenThrow(new DataAccessResourceFailureException("private database password=secret"));
        var failed = request("GET", "/api/company/applications/8/cv", null, null);
        assertThat(failed.statusCode()).isEqualTo(503);
        assertThat(new String(failed.body(), StandardCharsets.UTF_8)).doesNotContain("secret", "password");
        when(service.candidates(42, 10, 0, null)).thenReturn(new CandidatePage(List.of(), 0, 10, 0, 0));
        assertThat(request("GET", "/api/company/internships/10/candidates", null, null).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/api/student/cv", null, null).statusCode()).isEqualTo(403);
    }
    @Test
    void multipartPhotoUsesRevisionAndRejectsMalformedAndOversizedUploads() throws Exception {
        String token = login(Role.STUDENT);
        when(service.uploadPhoto(eq(42L), eq(2), any())).thenAnswer(invocation -> {
            org.springframework.web.multipart.MultipartFile file = invocation.getArgument(2);
            assertThat(file.getBytes()).containsExactly(1, 2, 3);
            return cv();
        });
        assertThat(multipart("2", new byte[] {1, 2, 3}, token).statusCode()).isEqualTo(200);
        verify(service).uploadPhoto(eq(42L), eq(2), any());
        assertThat(multipart("nonsense", new byte[] {1}, token).statusCode()).isEqualTo(400);
        assertThat(multipart("2", new byte[2097153], token).statusCode()).isEqualTo(413);
        assertThat(request("DELETE", "/api/student/cv/photo", null, token).statusCode()).isEqualTo(400);
        when(service.deletePhoto(42, 2)).thenThrow(CvException.stale());
        assertThat(request("DELETE", "/api/student/cv/photo?revision=2", null, token).statusCode()).isEqualTo(409);
    }
    private Cv cv() { return new Cv(8, "123", "Ada", "Lovelace", "ada@example.com", "", "", "", 2, false, List.of(), List.of(), List.of(), List.of()); }
    private String login(Role role) throws Exception {
        var account = new AccountRepository.Account(42, "test.user", passwords.encode("Test-password-42"), role, true);
        when(accounts.findByUsername(account.username())).thenReturn(Optional.of(account));
        when(accounts.findById(42)).thenReturn(Optional.of(account));
        assertThat(request("POST", "/api/auth/login", json.writeValueAsString(Map.of("username", account.username(), "password", "Test-password-42", "role", role.name())), csrf()).statusCode()).isEqualTo(200);
        return csrf();
    }
    private String csrf() throws Exception { return json.readTree(request("GET", "/api/auth/csrf", null, null).body()).get("token").asText(); }
    private HttpResponse<byte[]> request(String method, String path, String body, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) builder.header("Content-Type", "application/json");
        if (token != null) builder.header("X-CSRF-TOKEN", token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }
    private HttpResponse<byte[]> multipart(String revision, byte[] image, String token) throws Exception {
        String boundary = "CvTestBoundary";
        byte[] start = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"revision\"\r\n\r\n" + revision
                + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"photo.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] end = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/student/cv/photo"))
                .header("X-CSRF-TOKEN", token).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofByteArray(start), HttpRequest.BodyPublishers.ofByteArray(image), HttpRequest.BodyPublishers.ofByteArray(end)));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}
