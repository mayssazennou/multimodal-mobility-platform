package ma.mobility.gateway;

import jakarta.servlet.http.HttpServletRequest;
import ma.mobility.canonical.ApiError;
import ma.mobility.canonical.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.UUID;

/** Même format d'erreur que les opérateurs : ApiError { code, message, correlationId }. */
@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
                       MissingRequestHeaderException.class})
    ResponseEntity<ApiError> badRequest(Exception e, HttpServletRequest request) {
        String message = switch (e) {
            case MissingServletRequestParameterException p -> "paramètre manquant : " + p.getParameterName();
            case MissingRequestHeaderException h -> "en-tête manquant : " + h.getHeaderName();
            case MethodArgumentTypeMismatchException t -> "valeur invalide pour « " + t.getName() + " »"
                    + ("date".equals(t.getName()) ? " (format attendu : AAAA-MM-JJ)" : "");
            default -> "requête invalide";
        };
        return error(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, message, request);
    }

    @ExceptionHandler(InvalidQuoteRequestException.class)
    ResponseEntity<ApiError> invalidQuote(InvalidQuoteRequestException e, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, e.getMessage(), request);
    }

    @ExceptionHandler(QuoteUnavailableException.class)
    ResponseEntity<ApiError> quoteUnavailable(QuoteUnavailableException e, HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.PROVIDER_UNAVAILABLE, e.getMessage(), request);
    }

    /** Le saga-service ne répond pas (arrêté, injoignable, trop lent). */
    @ExceptionHandler(ResourceAccessException.class)
    ResponseEntity<ApiError> sagaUnavailable(ResourceAccessException e, HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.PROVIDER_UNAVAILABLE,
                "saga-service indisponible", request);
    }

    static ResponseEntity<ApiError> error(HttpStatus status, ErrorCode code, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new ApiError(code, message, correlationId(request)));
    }

    /** Identifiant de corrélation : l'en-tête traceparent s'il existe, sinon un UUID. */
    static String correlationId(HttpServletRequest request) {
        String traceparent = request.getHeader("traceparent");
        return traceparent != null ? traceparent : UUID.randomUUID().toString();
    }
}
