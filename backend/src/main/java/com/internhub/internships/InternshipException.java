package com.internhub.internships;

import org.springframework.http.HttpStatus;

public class InternshipException extends RuntimeException {
    private final HttpStatus status;
    private InternshipException(HttpStatus status, String message) { super(message); this.status = status; }
    public HttpStatus status() { return status; }
    public static InternshipException invalid(String message) { return new InternshipException(HttpStatus.BAD_REQUEST, message); }
    public static InternshipException missing() { return new InternshipException(HttpStatus.NOT_FOUND, "Internship was not found"); }
    public static InternshipException stale() { return new InternshipException(HttpStatus.CONFLICT, "Internship changed; reload it before saving"); }
    public static InternshipException history() { return new InternshipException(HttpStatus.CONFLICT, "Internship has retained history; close or archive it instead of deleting it"); }
}
