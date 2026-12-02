package ma.mobility.gateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.mobility.canonical.ApiError;
import ma.mobility.canonical.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Authentification minimale : toute requête /api/** doit porter l'en-tête X-API-Key. /actuator/health reste ouvert. */
@Component
class ApiKeyFilter extends OncePerRequestFilter {

    private final byte[] expectedKey;
    private final ObjectMapper json;

    ApiKeyFilter(@Value("${gateway.api-key}") String apiKey, ObjectMapper json) {
        this.expectedKey = apiKey.getBytes(StandardCharsets.UTF_8);
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader("X-API-Key");
        boolean ok = provided != null
                && MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(json.writeValueAsString(new ApiError(
                    ErrorCode.UNAUTHORIZED, "clé API manquante ou invalide", ApiExceptionHandler.correlationId(request))));
            return;
        }
        chain.doFilter(request, response);
    }
}
