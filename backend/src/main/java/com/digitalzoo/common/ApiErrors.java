package com.digitalzoo.common;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiErrors {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(ApiErrors.class);
    @ExceptionHandler(com.mongodb.MongoException.class) ResponseEntity<ProblemDetail> mongoUnavailable(HttpServletRequest request){return error(503,"DOCUMENT_SERVICE_UNAVAILABLE","Educational content is temporarily unavailable; operational records remain separate",request);}
    @ExceptionHandler({org.springframework.web.bind.MissingServletRequestParameterException.class,org.springframework.web.bind.MissingRequestHeaderException.class,org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,jakarta.validation.ConstraintViolationException.class,org.springframework.web.method.annotation.HandlerMethodValidationException.class})
    ResponseEntity<ProblemDetail> parameters(HttpServletRequest request){return error(400,"INVALID_REQUEST","Check the required fields, headers and parameter formats",request);}
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class) ResponseEntity<ProblemDetail> uploadSize(HttpServletRequest request){return error(413,"UPLOAD_TOO_LARGE","The file exceeds the configured upload limit",request);}
    @ExceptionHandler(ApiException.class) ResponseEntity<ProblemDetail> domain(ApiException e, HttpServletRequest request) {
        return error(e.status(),e.code(),e.getMessage(),request);
    }
    @ExceptionHandler(MethodArgumentNotValidException.class) ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException e, HttpServletRequest request) {
        var response=error(400,"VALIDATION_FAILED","Check the highlighted fields",request);
        response.getBody().setProperty("fieldErrors",e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(f->f.getField(),f->f.getDefaultMessage()==null?"Invalid value":f.getDefaultMessage(),(a,b)->a)));
        return response;
    }
    @ExceptionHandler(HttpMessageNotReadableException.class) ResponseEntity<ProblemDetail> malformed(HttpServletRequest request) {
        return error(400,"INVALID_REQUEST","The request contains invalid or unsupported fields",request);
    }
    @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<ProblemDetail> constraint(HttpServletRequest request) {
        return error(409,"DATA_CONFLICT","A unique value or referenced record conflicts with this operation",request);
    }
    @ExceptionHandler(AccessDeniedException.class) ResponseEntity<ProblemDetail> forbidden(HttpServletRequest request) {
        return error(403,"ACCESS_DENIED","You do not have permission for this operation",request);
    }
    @ExceptionHandler(DataAccessException.class) ResponseEntity<ProblemDetail> unavailable(HttpServletRequest request) {
        return error(503,"DATABASE_UNAVAILABLE","The data service is temporarily unavailable",request);
    }
    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class) ResponseEntity<ProblemDetail> stale(HttpServletRequest request) {
        return error(409,"STALE_RECORD","The record changed; reload it before retrying",request);
    }
    @ExceptionHandler(Exception.class) ResponseEntity<ProblemDetail> unexpected(Exception exception,HttpServletRequest request) {
        var result=error(500,"INTERNAL_ERROR","The operation could not be completed",request);
        LOG.error("Request failure category={} location={} correlation={}",exception.getClass().getSimpleName(),exception.getStackTrace().length==0?"unknown":exception.getStackTrace()[0],result.getBody().getProperties().get("correlationId"));
        return result;
    }
    private ResponseEntity<ProblemDetail> error(int status,String code,String detail,HttpServletRequest request) {
        var body=ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatusCode.valueOf(status),detail); body.setTitle(code.replace('_',' '));
        body.setProperty("code",code); body.setProperty("correlationId",UUID.randomUUID().toString());
        body.setProperty("path",request.getRequestURI()); return ResponseEntity.status(status).body(body);
    }
}
