package org.hcc.nextdeveloper.service.api;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({IllegalArgumentException.class,org.springframework.http.converter.HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String,Object>> invalidRequest(Exception error) {
        return ResponseEntity.badRequest().body(Map.of("errorCode","INVALID_REQUEST","message","Check the project ID, request key and required input fields"));
    }
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String,Object>> concurrentRequest(Exception error) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("errorCode","CONFLICTING_REQUEST","message","The request conflicts with an existing record; refresh and retry with its original request key"));
    }
    @ExceptionHandler(DomainRuleException.class)
    public ResponseEntity<Map<String, Object>> handleDomainRule(DomainRuleException ex, HttpServletRequest req) {
        HttpStatus status = switch (ex.getCode()) {
            case UNAUTHORIZED -> ex.getMessage() != null && ex.getMessage().contains("header")
                    || ex.getMessage() != null && (ex.getMessage().contains("credentials") || ex.getMessage().contains("Unknown"))
                    ? HttpStatus.UNAUTHORIZED
                    : HttpStatus.FORBIDDEN;
            case WRONG_PROJECT, EXPIRED_GRANT, SELF_APPROVAL_FORBIDDEN, AI_DECISION_FORBIDDEN, DATA_POLICY_VIOLATION ->
                    HttpStatus.FORBIDDEN;
            case STALE_REVISION, CONFLICTING_REPLAY, TASK_ALREADY_TERMINAL ->
                    HttpStatus.CONFLICT;
            case CHECK_UNAVAILABLE, CHECK_FAILED, REQUIRED_CHECKS_INCOMPLETE,
                    INVALID_STATE_TRANSITION, INVALID_ASSIGNMENT, INVALID_ATTRIBUTION, CAPABILITY_UNSUPPORTED ->
                    HttpStatus.UNPROCESSABLE_ENTITY;
            case VALIDATION_ERROR ->
                    ex.getMessage() != null && ex.getMessage().contains("not found")
                            ? HttpStatus.NOT_FOUND
                            : HttpStatus.BAD_REQUEST;
        };

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("errorCode", ex.getCode().name());
        body.put("message", ex.getMessage());
        body.put("path", req.getRequestURI());
        body.put("timestamp", Instant.now().toString());
        return ResponseEntity.status(status).body(body);
    }
}
