package edu.lms.common.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(annotations = org.springframework.web.bind.annotation.RestController.class)
public class ApiErrors {
    private final Clock clock;

    public ApiErrors(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ApiProblem.class)
    ResponseEntity<ErrorDto> problem(ApiProblem ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.status()).body(body(ex, request, Map.of()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorDto> fields(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(body(ApiProblem.invalid("Check the input fields"), request, errors));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            ServletRequestBindingException.class, ConstraintViolationException.class,
            HandlerMethodValidationException.class})
    ResponseEntity<ErrorDto> malformed(Exception ex, HttpServletRequest request) {
        return problem(ApiProblem.invalid("Malformed request or out-of-range parameter"), request);
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    ResponseEntity<ErrorDto> conflict(Exception ex, HttpServletRequest request) {
        return problem(ApiProblem.conflict("The change conflicts with existing data or a concurrent operation"), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorDto> unexpected(Exception ex, HttpServletRequest request) {
        if (ex instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(response.getStatusCode().value());
            return problem(new ApiProblem(status, status.name(), status.getReasonPhrase()), request);
        }
        org.slf4j.LoggerFactory.getLogger(ApiErrors.class).error("Request {} failed", RequestIds.get(request), ex);
        return problem(new ApiProblem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "The request could not be completed"), request);
    }

    public ErrorDto body(ApiProblem ex, HttpServletRequest request, Map<String, String> fields) {
        return new ErrorDto(ex.code(), ex.getMessage(), fields, clock.instant(), RequestIds.get(request));
    }
}
