package com.internhub.recommendations;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static com.internhub.recommendations.AiScorer.*;

public final class RecommendationModels {
    private RecommendationModels() {}
    public enum Status { READY, MISSING, STALE, CV_REQUIRED, EMPTY, NOT_CONFIGURED }
    public record Card(long internshipId, String title, String companyName, LocalDate startDate, LocalDate endDate,
            List<String> technologies, BigDecimal score, String explanation, Long applicationId, String applicationStatus) {}
    public record Page(Status status, List<Card> items, int page, int size, long totalElements, long totalPages,
            Instant generatedAt, Integer cvRevision) {}
    public record Query(int page, int size, String search) {}
    public record Application(long id, String status) {}
    public record Run(long id, Instant createdAt, List<Score> scores) {}
    public record Snapshot(long accountId, long studentId, int cvRevision, String cvText, List<InternshipInput> catalog,
            String fingerprint, Optional<Run> cached, boolean hasHistory, Map<Long, Application> applications) {}
}
