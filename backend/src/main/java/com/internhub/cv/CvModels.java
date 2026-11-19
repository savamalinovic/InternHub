package com.internhub.cv;

import java.time.LocalDate;
import java.util.List;

public final class CvModels {
    private CvModels() {}
    public record Cv(long studentId, String indexNumber, String firstName, String lastName, String email,
            String phone, String address, String summary, int revision, boolean hasPhoto,
            List<Education> education, List<Experience> experience, List<Skill> skills, List<String> interests) {}
    public record WriteRequest(String firstName, String lastName, String email, String phone, String address,
            String summary, Integer revision, List<Education> education, List<Experience> experience,
            List<Skill> skills, List<String> interests) {}
    public record Education(String type, String institution, String qualification, String description,
            LocalDate startDate, LocalDate endDate) {}
    public record Experience(String type, String organization, String position, String description,
            LocalDate startDate, LocalDate endDate) {}
    public record Skill(String name, String description) {}
    public record Photo(byte[] bytes, String contentType) {}
    public record Candidate(long applicationId, long studentId, String firstName, String lastName, String status, boolean hasCv) {}
    public record CandidatePage(List<Candidate> items, int page, int size, long totalElements, long totalPages) {}
}
