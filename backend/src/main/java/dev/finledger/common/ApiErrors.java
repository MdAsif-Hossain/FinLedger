package dev.finledger.common;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiErrors {
    private final io.micrometer.core.instrument.MeterRegistry meters;
    public ApiErrors(io.micrometer.core.instrument.MeterRegistry meters) { this.meters=meters; }
    @ExceptionHandler(ApiException.class)
    ResponseEntity<?> domain(ApiException ex) {
        String trace=org.slf4j.MDC.get("traceId");
        return ResponseEntity.status(ex.status).body(Map.of("status",ex.status,"code",ex.code,"detail",ex.getMessage(),"traceId",trace==null?UUID.randomUUID().toString():trace));
    }
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, org.springframework.http.converter.HttpMessageNotReadableException.class})
    ResponseEntity<?> malformed(Exception ex) { return domain(new ApiException(400,"MALFORMED_REQUEST","Check the request format.")); }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<?> database(Exception ex) {
        String reason=ex instanceof org.springframework.dao.PessimisticLockingFailureException || ex instanceof org.springframework.dao.QueryTimeoutException ? "LOCK_TIMEOUT" : "DATABASE";
        meters.counter("finledger.posting.failures","reason",reason).increment();
        return domain(new ApiException(503,"POSTING_UNAVAILABLE","The operation could not be completed. Retry safely with the same key."));
    }
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<?> oversized(Exception ex) { return domain(new ApiException(413,"FILE_TOO_LARGE","Maximum statement size is 1 MiB.")); }
}
