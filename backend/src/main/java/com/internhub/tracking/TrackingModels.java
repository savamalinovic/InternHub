package com.internhub.tracking;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class TrackingModels {
    private TrackingModels() {}

    public record Practice(long applicationId, long internshipId, String title, String companyName,
            String studentFirstName, String studentLastName, String indexNumber, LocalDate startDate, LocalDate endDate) {}
    public record Evaluation(String feedback, Integer grade, int revision, Instant updatedAt) {
        public static Evaluation empty() { return new Evaluation("", null, 0, null); }
    }
    public record Detail(Practice practice, Evaluation companyEvaluation, Evaluation facultyEvaluation, int gradeMin, int gradeMax) {}
    public record Entry(long id, LocalDate weekStart, String activities, int revision, Instant updatedAt) {}
    public record EntryRequest(String activities, Integer revision) {}
    public record EvaluationRequest(String feedback, Integer grade, Integer revision) {}
    public record Page<T>(List<T> items, int page, int size, long totalElements, long totalPages) {}
    public record Query(int page, int size, String search) {}
}
