package com.warehouse.api;

import com.warehouse.api.ApiViews.ErrorView;
import com.warehouse.inventory.InsufficientStockException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;

/**
 * Turns exceptions from the domain into HTTP errors: {"error": type, "message": ..., "trace": ...}.
 * Rule violations are 4xx; anything unexpected is a 500 with the stack trace, which is also logged
 * (and shows on the Console page).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static ResponseEntity<ErrorView> error(HttpStatus status, Exception e, boolean withTrace) {
        String trace = null;
        if (withTrace) {
            StringWriter text = new StringWriter();
            e.printStackTrace(new PrintWriter(text));
            trace = text.toString();
        }
        return ResponseEntity.status(status).body(new ErrorView(e.getClass().getSimpleName(), String.valueOf(e.getMessage()), trace));
    }

    @ExceptionHandler({NoSuchElementException.class, NoResourceFoundException.class})
    public ResponseEntity<ErrorView> notFound(Exception e) {
        return error(HttpStatus.NOT_FOUND, e, false);
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeParseException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorView> badRequest(Exception e) {
        return error(HttpStatus.BAD_REQUEST, e, false);
    }

    @ExceptionHandler({IllegalStateException.class, InsufficientStockException.class})
    public ResponseEntity<ErrorView> conflict(Exception e) {
        return error(HttpStatus.CONFLICT, e, false);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorView> unexpected(Exception e) {
        log.error("Unexpected exception in the API", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, e, true);
    }
}
