package org.campusrepair.common.api;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.campusrepair.common.api.CommonDtos.ApiError;
import org.campusrepair.common.api.CommonDtos.FieldError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(org.springframework.security.authentication.BadCredentialsException.class)
    public ResponseEntity<ApiError> loginFailed() {
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "账号或密码错误");
    }

    @ExceptionHandler(NotImplementedException.class)
    public ResponseEntity<ApiError> notImplemented() {
        return error(HttpStatus.NOT_IMPLEMENTED, "NOT_IMPLEMENTED", "Business operation is not implemented.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException exception) {
        BindingResult result = exception.getBindingResult();
        List<FieldError> fields = result.getFieldErrors().stream()
            .map(field -> new FieldError(field.getField(), field.getDefaultMessage()))
            .toList();
        return validationError(fields);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> invalidMethodArgument(HandlerMethodValidationException exception) {
        List<FieldError> fields = exception.getParameterValidationResults().stream()
            .flatMap(result -> result.getResolvableErrors().stream().map(error ->
                new FieldError(result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
            .toList();
        return validationError(fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> invalidValue(ConstraintViolationException exception) {
        return validationError(exception.getConstraintViolations().stream()
            .map(violation -> new FieldError(violation.getPropertyPath().toString(), violation.getMessage()))
            .toList());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException exception) {
        return validationError(List.of(new FieldError(exception.getName(), "Invalid field type or value.")));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiError> missingPart(MissingServletRequestPartException exception) {
        return validationError(List.of(new FieldError(exception.getRequestPartName(), "Required field.")));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> missingParameter(MissingServletRequestParameterException exception) {
        return validationError(List.of(new FieldError(exception.getParameterName(), "Required field.")));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadableBody() {
        return error(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Malformed request body.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> unsupportedContentType() {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "Unsupported content type.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> oversizedUpload() {
        return error(HttpStatus.CONTENT_TOO_LARGE, "PAYLOAD_TOO_LARGE", "Upload exceeds the size limit.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> invalidAttachment(ResponseStatusException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        String code = switch (status) {
            case BAD_REQUEST -> "VALIDATION_ERROR";
            case CONTENT_TOO_LARGE -> "PAYLOAD_TOO_LARGE";
            default -> status.name();
        };
        return ResponseEntity.status(status)
            .body(new ApiError(code, exception.getReason(), List.of(new FieldError("file", exception.getReason()))));
    }

    private ResponseEntity<ApiError> validationError(List<FieldError> fields) {
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR", "Request validation failed.", fields));
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ApiError(code, message, List.of()));
    }
}
