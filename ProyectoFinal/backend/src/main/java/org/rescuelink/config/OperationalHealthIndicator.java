package org.rescuelink.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Indicador de salud operativo personalizado para Spring Boot Actuator (ISO/IEC 25010 Confiabilidad y Monitoreo).
 * Expone telemetría de memoria JVM, nodo de ejecución e integración externa en /actuator/health.
 */
@Component("rescueLinkOperations")
public class OperationalHealthIndicator implements HealthIndicator {

    @Value("${application.instance-id:${HOSTNAME:rescuelink-node-local}}")
    private String instanceId;

    @Value("${application.integrations.resend.enabled:false}")
    private boolean resendEnabled;

    @Override
    public Health health() {
        Runtime rt = Runtime.getRuntime();
        long maxMemoryMb = rt.maxMemory() / (1024 * 1024);
        long allocatedMb = rt.totalMemory() / (1024 * 1024);
        long freeAllocatedMb = rt.freeMemory() / (1024 * 1024);
        long usedMemoryMb = allocatedMb - freeAllocatedMb;
        double usageRatio = maxMemoryMb > 0 ? (double) usedMemoryMb / maxMemoryMb : 0.0;

        Health.Builder builder = usageRatio < 0.92 ? Health.up() : Health.status("DEGRADED_MEMORY");

        return builder
                .withDetail("instanceId", instanceId)
                .withDetail("heapUsedMb", usedMemoryMb)
                .withDetail("heapMaxMb", maxMemoryMb)
                .withDetail("heapUsagePercent", Math.round(usageRatio * 1000.0) / 10.0)
                .withDetail("availableProcessors", rt.availableProcessors())
                .withDetail("externalMailMode", resendEnabled ? "LIVE_RESEND_API" : "RESILIENT_SANDBOX")
                .build();
    }
}
