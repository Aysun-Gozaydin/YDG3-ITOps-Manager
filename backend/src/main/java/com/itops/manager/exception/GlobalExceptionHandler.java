package com.itops.manager.exception;

import com.itops.manager.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Merkezi hata yönetimi: istisnaları tutarlı JSON cevaplarına çevirir.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getMessage(), request);
    }

    @ExceptionHandler(LoginFailedException.class)
    public ResponseEntity<ErrorResponse> handleLoginFailed(LoginFailedException ex, HttpServletRequest request) {
        return build(HttpStatus.UNAUTHORIZED, LoginFailedException.PUBLIC_MESSAGE, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> fieldErrors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(new ErrorResponse(OffsetDateTime.now(), status.value(),
                status.getReasonPhrase(), "Doğrulama hatası", request.getRequestURI(), fieldErrors));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleUnreadable(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "İstek gövdesi veya parametresi okunamadı (geçersiz değer)", request);
    }

    /**
     * Veritabanı kuralı (CHECK, UNIQUE, FK, trigger) ihlali. Bilinen kurallar Service'te önce kontrol
     * edilip anlamlı mesajla dondurulur; buraya düşmesi yarış durumu veya beklenmeyen bir ihlal demektir.
     * Bilinen kısıt/trigger'lar DatabaseErrorMapper ile anlamlı mesaja çevrilir; diğerleri genel mesaj alır.
     * Veritabanı iç mesajı istemciye yansıtılmaz.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        ApiException mapped = DatabaseErrorMapper.map(ex);
        return build(mapped.getStatus(), mapped.getMessage(), request);
    }

    /**
     * DataIntegrityViolationException dışındaki veritabanı hataları: plpgsql RAISE (P0001),
     * geçersiz değer biçimi (22xxx) ve COMMIT anında çalışan ertelenmiş trigger ihlali
     * (TransactionSystemException / JpaSystemException içinde). Taninmayan hata (örnek bağlantı
     * kopmasi) 500 olarak kalır.
     */
    @ExceptionHandler({DataAccessException.class, TransactionSystemException.class})
    public ResponseEntity<ErrorResponse> handleDataAccess(Exception ex, HttpServletRequest request) throws Exception {
        ApiException mapped = DatabaseErrorMapper.mapOrNull(ex);
        if (mapped == null) {
            throw ex;
        }
        return build(mapped.getStatus(), mapped.getMessage(), request);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "Zorunlu bir istek parametresi eksik", request);
    }

    private ResponseEntity<ErrorResponse> build(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
