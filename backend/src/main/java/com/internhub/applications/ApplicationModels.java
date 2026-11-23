package com.internhub.applications;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ApplicationModels {
    private ApplicationModels() {}

    public enum Status { PENDING, ACCEPTED, REJECTED }
    public record Internship(long id, long companyId, String companyName, String title,
            String description, String requirements, LocalDate startDate, LocalDate endDate,
            List<String> technologies, boolean available, Long applicationId, String applicationStatus) {}
    public record Application(long id, Internship internship, Status status, Instant appliedAt, Instant decidedAt) {}
    public record Page<T>(List<T> items, int page, int size, long totalElements, long totalPages) {}
    public record Option(long id, String name) {}
    public record Filters(List<Option> companies, List<Option> technologies) {}
    public record Decision(Status status) {}
    public record Query(int page, int size, String title, Long companyId, Long technologyId) {}
}
