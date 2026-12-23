package com.example.tokencluster.api;

import com.hazelcast.core.HazelcastInstanceNotActiveException;
import com.hazelcast.core.MemberLeftException;
import com.hazelcast.core.OperationTimeoutException;
import com.hazelcast.spi.exception.TargetNotMemberException;
import com.hazelcast.splitbrainprotection.SplitBrainProtectionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/** Turns failures into short JSON the web page can show as is. */
@RestControllerAdvice
public class ApiErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    @ExceptionHandler(TokenRefusedException.class)
    public ResponseEntity<Map<String, Object>> refused(TokenRefusedException e) {
        Map<String, Object> body = body("REFUSED", e.getMessage());
        body.put("token", e.token());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(TokenNotFoundException.class)
    public ResponseEntity<Map<String, Object>> notFound(TokenNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body("NOT_FOUND", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(body("BAD_REQUEST", e.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> other(Exception e) {
        // Hazelcast exceptions can arrive wrapped (executor, futures): look through the cause chain.
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SplitBrainProtectionException) {
                return unavailable("BELOW_MIN_MEMBERS", "cluster below minimum members, writes refused");
            }
            if (t instanceof MemberLeftException || t instanceof TargetNotMemberException
                    || t instanceof OperationTimeoutException) {
                return unavailable("CLUSTER_CHANGING", "a member just left and partitions are moving, try again");
            }
            if (t instanceof HazelcastInstanceNotActiveException) {
                return unavailable("MEMBER_STOPPED", "this laptop's Hazelcast member is shutting down");
            }
        }
        if (e instanceof IllegalStateException) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(body("REFUSED", e.getMessage()));
        }
        log.error("Unexpected error", e);
        return ResponseEntity.internalServerError().body(body("ERROR", e.toString()));
    }

    private static ResponseEntity<Map<String, Object>> unavailable(String code, String message) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body(code, message));
    }

    private static Map<String, Object> body(String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", code);
        body.put("message", message);
        return body;
    }
}
