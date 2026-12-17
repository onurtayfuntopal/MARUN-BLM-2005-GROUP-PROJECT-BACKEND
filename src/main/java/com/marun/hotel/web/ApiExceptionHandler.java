package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Bütün hatalar {@code application/problem+json} ve sabit bir {@code code} ile döner. Beklenmeyen hatanın
 * ayrıntısı istemciye gönderilmez, yalnızca loglanır.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Bir alanın doğrulama hatası. */
    public record FieldProblem(String field, String message) {
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e) {
        HttpStatus status = ApiErrors.status(e.getCode());
        return ResponseEntity.status(status).body(ApiErrors.problem(status, e.getCode(), e.getMessage()));
    }

    /** Servis kontrolünden kaçan bir veritabanı kısıtı; ayrıntısı iç yapıyı gösterir, gönderilmez. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrity(DataIntegrityViolationException e) {
        log.warn("Veritabanı kısıtı ihlali: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiErrors.problem(HttpStatus.CONFLICT,
                ApiErrors.CONFLICT, "İşlem başka bir değişiklikle çakıştı; lütfen tekrar deneyin"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        log.error("Beklenmeyen hata", e);
        return ResponseEntity.internalServerError().body(ApiErrors.problem(HttpStatus.INTERNAL_SERVER_ERROR,
                ApiErrors.INTERNAL_ERROR, "Beklenmeyen bir hata oluştu"));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        List<FieldProblem> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldProblem(f.getField(), message(f)))
                .toList();
        ProblemDetail problem = invalid(errors);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
                                                                            HttpHeaders headers,
                                                                            HttpStatusCode status,
                                                                            WebRequest request) {
        List<FieldProblem> errors = ex.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream().map(err -> new FieldProblem(
                        r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
                .toList();
        return handleExceptionInternal(ex, invalid(errors), headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        ProblemDetail problem = ApiErrors.problem(HttpStatus.BAD_REQUEST, DomainException.VALIDATION_FAILED,
                "İstek gövdesi okunamadı; alanların biçimini kontrol edin");
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** Spring'in ürettiği bütün hatalara kod eklenir. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body,
                                                             @Nullable HttpHeaders headers, HttpStatusCode status,
                                                             WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail p ? p
                : ProblemDetail.forStatus(status);
        if (problem.getProperties() == null || !problem.getProperties().containsKey(ApiErrors.CODE)) {
            problem.setProperty(ApiErrors.CODE, ApiErrors.codeFor(status.value()));
        }
        if (status.is5xxServerError()) {
            log.error("İstek işlenemedi", ex);
            problem.setDetail("Beklenmeyen bir hata oluştu");
        }
        return super.handleExceptionInternal(ex, problem, headers, status, request);
    }

    private static ProblemDetail invalid(List<FieldProblem> errors) {
        ProblemDetail problem = ApiErrors.problem(HttpStatus.BAD_REQUEST, DomainException.VALIDATION_FAILED,
                "Girilen bilgiler geçersiz");
        problem.setProperty(ApiErrors.ERRORS, errors);
        return problem;
    }

    private static String message(FieldError error) {
        return error.getDefaultMessage() == null ? "Geçersiz değer" : error.getDefaultMessage();
    }
}
