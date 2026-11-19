package com.internhub.faculty;

import java.util.List;

public final class FacultyModels {
    private FacultyModels() {}

    public record Page<T>(List<T> items, int page, int size, long totalElements, long totalPages) {}
    public record Company(long id, long accountId, String username, String name, String email,
            String description, String address, boolean active) {}
    public record Student(long id, long accountId, String username, String indexNumber,
            String firstName, String lastName, String email, boolean active) {}
    public record CreateCompany(String username, String password, String name, String email,
            String description, String address, Boolean active) {
        @Override public String toString() { return "CreateCompany[redacted]"; }
    }
    public record CreateStudent(String username, String password, String indexNumber,
            String firstName, String lastName, String email) {
        @Override public String toString() { return "CreateStudent[redacted]"; }
    }
    public record UpdateStudent(String indexNumber, String firstName, String lastName, String email) {}
    public record CompanyStatus(Boolean active) {}
    public record ImportError(long row, String message) {}
    public record ImportResult(int imported, List<ImportError> errors) {}
}
