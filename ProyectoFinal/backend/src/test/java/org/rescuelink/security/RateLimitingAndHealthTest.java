package org.rescuelink.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rescuelink.config.OperationalHealthIndicator;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@DisplayName("ISO 25010 Rendimiento & Confiabilidad: Rate Limiting Bucket4j y Health Indicator")
class RateLimitingAndHealthTest {

    @Test
    @DisplayName("1. RateLimitingFilter permite tráfico dentro del umbral e inyecta X-Instance-Id y cuota")
    void debePermitirPeticionesDentroDelUmbralEInyectarCabeceras() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter();
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "requestsPerMinute", 2L);
        ReflectionTestUtils.setField(filter, "instanceId", "replica-node-01");

        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/animales/adopcion");
        req1.setRemoteAddr("192.168.1.50");
        MockHttpServletResponse res1 = new MockHttpServletResponse();

        filter.doFilter(req1, res1, chain);

        assertThat(res1.getStatus()).isEqualTo(200);
        assertThat(res1.getHeader("X-Instance-Id")).isEqualTo("replica-node-01");
        assertThat(res1.getHeader("X-Rate-Limit-Remaining")).isEqualTo("1");
        verify(chain, times(1)).doFilter(req1, res1);
    }

    @Test
    @DisplayName("2. RateLimitingFilter bloquea ráfagas abusivas con HTTP 429 RFC 7807 Problem Details")
    void debeBloquearConHttp429AlExcederCapacidadDelTokenBucket() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter();
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "requestsPerMinute", 1L);
        ReflectionTestUtils.setField(filter, "instanceId", "replica-node-02");

        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/adopciones/postular");
        req1.setRemoteAddr("10.0.0.99");
        filter.doFilter(req1, new MockHttpServletResponse(), chain);

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/adopciones/postular");
        req2.setRemoteAddr("10.0.0.99");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);

        assertThat(res2.getStatus()).isEqualTo(429);
        assertThat(res2.getContentType()).contains("application/problem+json");
        assertThat(res2.getContentAsString()).contains("rate-limit-exceeded");
        assertThat(res2.getHeader("Retry-After")).isNotBlank();
    }

    @Test
    @DisplayName("3. OperationalHealthIndicator reporta estado UP con métricas de memoria JVM")
    void healthIndicatorDebeReportarEstadoUpYDetallesOperativos() {
        OperationalHealthIndicator indicator = new OperationalHealthIndicator();
        ReflectionTestUtils.setField(indicator, "instanceId", "replica-node-01");
        ReflectionTestUtils.setField(indicator, "resendEnabled", false);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("instanceId", "replica-node-01");
        assertThat(health.getDetails()).containsKey("heapUsedMb");
        assertThat(health.getDetails()).containsKey("heapUsagePercent");
    }
}
