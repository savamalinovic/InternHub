package com.internhub.faculty;

import org.springframework.http.HttpStatus;

final class FacultyException extends RuntimeException {
    private final HttpStatus status;

    FacultyException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    HttpStatus status() { return status; }
    static FacultyException invalid(String message) { return new FacultyException(HttpStatus.BAD_REQUEST, message); }
    static FacultyException missing(String message) { return new FacultyException(HttpStatus.NOT_FOUND, message); }
    static FacultyException conflict(String message) { return new FacultyException(HttpStatus.CONFLICT, message); }
}
