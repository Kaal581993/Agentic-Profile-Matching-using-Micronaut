package com.airtribe.recruiter.api;

import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.exception.AppException;
import io.micronaut.core.convert.exceptions.ConversionErrorException;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Error;
import io.micronaut.http.codec.CodecException;
import io.micronaut.http.exceptions.ContentLengthExceededException;
import io.micronaut.http.exceptions.HttpStatusException;
import io.micronaut.json.JsonSyntaxException;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.web.router.exceptions.UnsatisfiedRouteException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

@Controller
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Serdeable
    public record ProblemPayload(
            URI type,
            String title,
            int status,
            String detail,
            String errorCode,
            Instant timestamp,
            String path,
            Map<String, String> fieldErrors
    ) {
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleAppException(HttpRequest<?> request, AppException ex) {
        return buildProblem(ex.getStatus(), ex.getErrorCode(), ex.getStatus().getReason(), ex.getMessage(), request, null);
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleConstraintViolation(HttpRequest<?> request, ConstraintViolationException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(v ->
                fieldErrors.putIfAbsent(v.getPropertyPath().toString(), v.getMessage())
        );
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED",
                "Validation Failed",
                "Request validation failed.",
                request,
                fieldErrors
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleJsonSyntax(HttpRequest<?> request, JsonSyntaxException ex) {
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "MALFORMED_JSON",
                "Malformed Request Body",
                "Request body could not be parsed as valid JSON.",
                request,
                null
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleConversionError(HttpRequest<?> request, ConversionErrorException ex) {
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "INVALID_PARAMETER_TYPE",
                "Invalid Parameter",
                "Invalid parameter value: " + ex.getMessage(),
                request,
                null
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleUnsatisfiedRoute(HttpRequest<?> request, UnsatisfiedRouteException ex) {
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "MISSING_PARAMETER",
                "Missing Request Parameter",
                ex.getMessage(),
                request,
                null
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleIllegalArgument(HttpRequest<?> request, IllegalArgumentException ex) {
        return buildProblem(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "Bad Request", ex.getMessage(), request, null);
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleForbidden(HttpRequest<?> request, SecurityException ex) {
        log.warn("Security violation on {}: {}", request.getPath(), ex.getMessage());
        return buildProblem(HttpStatus.FORBIDDEN, "SECURITY_VIOLATION", "Forbidden", ex.getMessage(), request, null);
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleNotFound(HttpRequest<?> request, NoSuchElementException ex) {
        return buildProblem(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Not Found", ex.getMessage(), request, null);
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handlePayloadTooLarge(HttpRequest<?> request, ContentLengthExceededException ex) {
        return buildProblem(
                HttpStatus.REQUEST_ENTITY_TOO_LARGE,
                "PAYLOAD_TOO_LARGE",
                "Payload Too Large",
                "Uploaded file(s) exceed the configured size limit (10MB per file / 50MB per request).",
                request,
                null
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleCodecError(HttpRequest<?> request, CodecException ex) {
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "MALFORMED_JSON",
                "Malformed Request Body",
                "Request body could not be parsed as valid JSON.",
                request,
                null
        );
    }

    @Error(status = HttpStatus.UNSUPPORTED_MEDIA_TYPE, global = true)
    public HttpResponse<ProblemPayload> handleUnsupportedMediaType(HttpRequest<?> request) {
        return buildProblem(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "UNSUPPORTED_MEDIA_TYPE",
                "Unsupported Media Type",
                "The requested Content-Type is not supported for this endpoint.",
                request,
                null
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleResumeParsing(HttpRequest<?> request, ResumeParsingException ex) {
        return buildProblem(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "RESUME_PARSING_FAILED",
                "Unprocessable Resume",
                ex.getMessage(),
                request,
                null
        );
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleHttpStatus(HttpRequest<?> request, HttpStatusException ex) {
        HttpStatus status = ex.getStatus();
        return buildProblem(status, "HTTP_" + status.getCode(), status.getReason(), ex.getMessage(), request, null);
    }

    @Error(global = true)
    public HttpResponse<ProblemPayload> handleUnexpected(HttpRequest<?> request, Throwable ex) {
        log.error("Unhandled error on {}", request.getPath(), ex);
        return buildProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_SERVER_ERROR",
                "Internal Server Error",
                "An unexpected error occurred. Please check server logs for details.",
                request,
                null
        );
    }

    private HttpResponse<ProblemPayload> buildProblem(
            HttpStatus status,
            String errorCode,
            String title,
            String detail,
            HttpRequest<?> request,
            Map<String, String> fieldErrors
    ) {
        ProblemPayload payload = new ProblemPayload(
                URI.create("https://airtribe.recruiter/errors/" + errorCode.toLowerCase()),
                title,
                status.getCode(),
                detail == null ? status.getReason() : detail,
                errorCode,
                Instant.now(),
                request != null ? request.getPath() : "",
                fieldErrors
        );
        return HttpResponse.status(status)
                .contentType(MediaType.APPLICATION_JSON_PROBLEM_TYPE)
                .body(payload);
    }
}
