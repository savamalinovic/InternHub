package com.internhub.internships;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class InternshipModels {
    private InternshipModels() {}

    public enum Status { DRAFT, PUBLISHED, CLOSED, ARCHIVED }
    public record Internship(long id, long companyId, String companyName, String title,
            String description, String requirements, LocalDate startDate, LocalDate endDate,
            Status status, int revision, Instant createdAt, List<String> technologies) {}
    public record Page(List<Internship> items, int page, int size, long totalElements, long totalPages) {}
    public record WriteRequest(String title, String description, String requirements,
            LocalDate startDate, LocalDate endDate, Status status, List<String> technologies, Integer revision) {}
}
