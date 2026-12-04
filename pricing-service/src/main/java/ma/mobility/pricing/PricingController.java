package ma.mobility.pricing;

import jakarta.servlet.http.HttpServletRequest;
import ma.mobility.canonical.ApiError;
import ma.mobility.canonical.ErrorCode;
import ma.mobility.pricing.Quotes.QuoteRequest;
import ma.mobility.pricing.Quotes.QuoteResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** API interne (v1) appelée par la gateway : POST /v1/quotes. Erreurs au format commun ApiError. */
@RestController
@RequestMapping("/v1")
public class PricingController {

    private final PricingService service;

    public PricingController(PricingService service) {
        this.service = service;
    }

    @PostMapping("/quotes")
    public QuoteResponse quote(@RequestBody QuoteRequest request) {
        return service.quote(request);
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> invalid(Exception e, HttpServletRequest request) {
        String correlationId = request.getHeader("traceparent");
        if (correlationId == null) correlationId = UUID.randomUUID().toString();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(ErrorCode.INVALID_REQUEST, e.getMessage(), correlationId));
    }
}
