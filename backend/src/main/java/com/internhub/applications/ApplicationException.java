package com.internhub.applications;

import org.springframework.http.HttpStatus;

public class ApplicationException extends RuntimeException {
    private final HttpStatus status;
    private ApplicationException(HttpStatus status, String message) { super(message); this.status = status; }
    public HttpStatus status() { return status; }
    public static ApplicationException invalid(String message) { return new ApplicationException(HttpStatus.BAD_REQUEST, message); }
    public static ApplicationException missing() { return new ApplicationException(HttpStatus.NOT_FOUND, "Internship or application was not found"); }
    public static ApplicationException duplicate() { return new ApplicationException(HttpStatus.CONFLICT, "You have already applied to this internship"); }
    public static ApplicationException decided() { return new ApplicationException(HttpStatus.CONFLICT, "This application has already been decided; reload the applicants"); }
}
