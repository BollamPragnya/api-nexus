package com.apinexus.server.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.context.request.WebRequest;

@RestControllerAdvice
public class Errors extends ResponseEntityExceptionHandler {
    private final ObjectMapper mapper;
    public Errors(ObjectMapper mapper) { this.mapper = mapper; }

    public record Error(String code, String message, String correlationId) {}

    public static Error body(HttpStatus status, String message) {
        return new Error(status.name(), message, MDC.get("correlationId"));
    }

    public void write(HttpServletResponse response, HttpStatus status) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), body(status, status.getReasonPhrase()));
    }

    @ExceptionHandler(Failure.class)
    ResponseEntity<Error> handle(Failure ex) {
        return ResponseEntity.status(ex.status).body(body(ex.status, ex.getMessage()));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object ignored,
            HttpHeaders headers, HttpStatusCode code, WebRequest request) {
        HttpStatus status = HttpStatus.valueOf(code.value());
        return new ResponseEntity<>(body(status, status.getReasonPhrase()), headers, status);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Error> unexpected(Exception ex) {
        logger.error("Request failed " + MDC.get("correlationId") + " " + ex.getClass().getSimpleName());
        return ResponseEntity.internalServerError().body(body(HttpStatus.INTERNAL_SERVER_ERROR, "Request failed"));
    }
}
