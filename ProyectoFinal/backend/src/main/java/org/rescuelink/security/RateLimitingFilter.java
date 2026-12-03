package org.rescuelink.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Filtro de Protección de Capacidad mediante algoritmo Token Bucket con Bucket4j
 * (ISO/IEC 25010 Rendimiento - Capacidad y Confiabilidad - Tolerancia a Fallos).
 * Añade trazabilidad del nodo (X-Instance-Id) para evidenciar balanceo de carga horizontal.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RateLimitingFilter extends OncePerRequestFilter {

    private final Map<String, Bucket> bucketsByClient = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${application.security.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${application.security.rate-limit.requests-per-minute:600}")
    private long requestsPerMinute;

    @Value("${application.instance-id:${HOSTNAME:rescuelink-node-local}}")
    private String instanceId;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        response.setHeader("X-Instance-Id", instanceId);

        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = resolveClientIp(request);
        Bucket bucket = bucketsByClient.computeIfAbsent(clientKey, k -> createNewBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        response.setHeader("X-Rate-Limit-Limit", String.valueOf(requestsPerMinute));
        response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));

        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
            return;
        }

        long waitForRefillSeconds = Math.max(1, probe.getNanosToWaitForRefill() / 1_000_000_000L);
        response.setHeader("Retry-After", String.valueOf(waitForRefillSeconds));
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/problem+json;charset=UTF-8");

        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "https://rescuelink.org/errors/rate-limit-exceeded");
        problem.put("title", "Límite de capacidad por minuto excedido");
        problem.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
        problem.put("detail", "Se ha superado la cuota máxima de peticiones permitidas. Reintente en " + waitForRefillSeconds + " segundos.");
        problem.put("instance", request.getRequestURI());
        problem.put("timestamp", Instant.now().toString());

        response.getWriter().write(objectMapper.writeValueAsString(problem));
    }

    private Bucket createNewBucket() {
        Bandwidth limit = Bandwidth.builder()
                .capacity(requestsPerMinute)
                .refillGreedy(requestsPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
