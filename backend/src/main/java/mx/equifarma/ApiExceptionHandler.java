package mx.equifarma;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(BusinessValidationException.class)
    public ResponseEntity<Map<String, Object>> validation(BusinessValidationException ex) {
        return ResponseEntity.unprocessableEntity().body(Map.of(
                "code", "ORDER_VALIDATION_FAILED", "message", ex.getMessage(), "errors", ex.errors()));
    }

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<Map<String, Object>> domain(DomainException ex) {
        return ResponseEntity.status(ex.status()).body(Map.of(
                "code", "REQUEST_REJECTED", "message", ex.getMessage()));
    }
}
