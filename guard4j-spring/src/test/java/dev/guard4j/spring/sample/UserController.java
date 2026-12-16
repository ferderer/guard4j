package dev.guard4j.spring.sample;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Sample REST controller demonstrating Guard4j error handling.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    @GetMapping("/{id}")
    public ResponseEntity<User> getUser(@PathVariable Long id) {
        // Validation example
        if (id <= 0) {
            throw new Guard4jException(CoreError.VALIDATION_FAILED)
                .with("field", "id")
                .with("value", id)
                .with("message", "User ID must be positive");
        }

        // Not found example
        if (id == 999) {
            throw new Guard4jException(CoreError.RESOURCE_NOT_FOUND)
                .with("resource", "User")
                .with("id", id);
        }

        // Business rule example
        if (id == 666) {
            throw new Guard4jException(CoreError.BUSINESS_RULE_VIOLATION)
                .with("rule", "restricted_user_access")
                .with("userId", id)
                .with("message", "Access to user " + id + " is restricted");
        }

        // Success case
        User user = new User(id, "User " + id, "user" + id + "@example.com");
        return ResponseEntity.ok(user);
    }

    @PostMapping
    public ResponseEntity<User> createUser(@RequestBody Map<String, String> userData) {
        String name = userData.get("name");
        String email = userData.get("email");

        // Validation examples
        if (name == null || name.trim().isEmpty()) {
            throw new Guard4jException(CoreError.REQUIRED_FIELD_MISSING)
                .with("field", "name")
                .with("message", "Name is required");
        }

        if (email == null || !email.contains("@")) {
            throw new Guard4jException(CoreError.INVALID_FORMAT)
                .with("field", "email")
                .with("value", email)
                .with("message", "Valid email is required");
        }

        // Conflict example
        if ("duplicate@example.com".equals(email)) {
            throw new Guard4jException(CoreError.RESOURCE_ALREADY_EXISTS)
                .with("resource", "User")
                .with("conflictField", "email")
                .with("value", email);
        }

        // Success case
        User user = new User(System.currentTimeMillis(), name, email);
        return ResponseEntity.ok(user);
    }

    @PutMapping("/{id}")
    public ResponseEntity<User> updateUser(@PathVariable Long id, @RequestBody Map<String, String> userData) {
        // Access control example
        if (id == 1) {
            throw new Guard4jException(CoreError.ACCESS_DENIED)
                .with("resource", "admin user")
                .with("operation", "modify")
                .with("userId", id);
        }

        // Optimistic locking example
        if ("conflict".equals(userData.get("trigger"))) {
            throw new Guard4jException(CoreError.RESOURCE_CONFLICT)
                .with("resource", "User")
                .with("id", id)
                .with("message", "User was modified by another process");
        }

        // External service example
        if ("service-error".equals(userData.get("trigger"))) {
            throw new Guard4jException(CoreError.EXTERNAL_SERVICE_UNAVAILABLE)
                .with("service", "user-validation-service")
                .with("operation", "validateUserData")
                .with("userId", id);
        }

        // Success case
        String name = userData.getOrDefault("name", "Updated User " + id);
        String email = userData.getOrDefault("email", "updated" + id + "@example.com");
        User user = new User(id, name, email);
        return ResponseEntity.ok(user);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        // Operation not allowed example
        if (id == 1) {
            throw new Guard4jException(CoreError.OPERATION_NOT_ALLOWED)
                .with("resource", "admin user")
                .with("operation", "delete")
                .with("userId", id);
        }

        // Rate limiting example
        if (id == 429) {
            throw new Guard4jException(CoreError.RATE_LIMIT_EXCEEDED)
                .with("operation", "delete")
                .with("limit", "10 per minute")
                .with("message", "Too many delete operations. Please try again later");
        }

        // Success case
        return ResponseEntity.noContent().build();
    }

    /**
     * Endpoint to trigger Spring framework exceptions for testing automatic mapping.
     */
    @GetMapping("/test/{errorType}")
    public ResponseEntity<String> testError(@PathVariable String errorType) throws Exception {
        switch (errorType.toLowerCase()) {
            case "validation":
                // This would normally be triggered by @Valid annotation
                throw new IllegalArgumentException("Invalid argument provided");

            case "missing-param":
                // This would normally be triggered by missing @RequestParam
                throw new org.springframework.web.bind.MissingServletRequestParameterException("name", "String");

            case "access-denied":
                // This would normally be triggered by Spring Security
                throw new org.springframework.security.access.AccessDeniedException("Access denied for testing");

            case "timeout":
                throw new Guard4jException(CoreError.EXTERNAL_SERVICE_TIMEOUT)
                    .with("operation", "test request")
                    .with("timeout", "30 seconds");

            default:
                return ResponseEntity.ok("No error triggered for type: " + errorType);
        }
    }

    /**
     * Simple User record for demonstration.
     */
    public record User(Long id, String name, String email) {}
}
