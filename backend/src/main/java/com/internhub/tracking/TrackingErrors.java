package com.internhub.tracking;

import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(basePackageClasses = TrackingController.class)
public class TrackingErrors {
    @ExceptionHandler(TrackingException.class)
    ResponseEntity<Map<String, String>> business(TrackingException exception) { return error(exception.status(), exception.getMessage()); }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, String>> conflict() { return error(HttpStatus.CONFLICT, "Record conflicts with retained data; reload and try again"); }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    ResponseEntity<Map<String, String>> invalid() { return error(HttpStatus.BAD_REQUEST, "Invalid practice tracking request"); }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Map<String, String>> unavailable() { return error(HttpStatus.SERVICE_UNAVAILABLE, "Practice tracking is temporarily unavailable"); }
    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) { return TrackingResponses.json(Map.of("error", message), status); }
}
