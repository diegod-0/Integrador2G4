package org.rescuelink.performance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rescuelink.config.CacheConfig;
import org.rescuelink.model.Albergue;
import org.rescuelink.model.Animal;
import org.rescuelink.model.enums.EspecieAnimal;
import org.rescuelink.model.enums.EstadoAnimal;
import org.rescuelink.model.enums.NivelEnergia;
import org.rescuelink.repository.AnimalRepository;
import org.rescuelink.service.AnimalService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verificación Empírica de Eficiencia de Desempeño (ISO/IEC 25010:2023 - Unidad 4).
 * Mide Tiempo de Respuesta (p50, p95, p99), Capacidad (RPS) y Efectividad del Caché Caffeine
 * bajo concurrencia multihilo frente a latencia simulada de consulta a base de datos.
 */
@SpringJUnitConfig(classes = {CacheConfig.class, PerformanceThroughputBenchmarkTest.BenchConfig.class})
@DisplayName("ISO 25010 Rendimiento: Benchmark Concurrente ANTES vs DESPUÉS de Caché Caffeine")
class PerformanceThroughputBenchmarkTest {

    static final AtomicInteger DB_CALL_COUNTER = new AtomicInteger(0);

    @Configuration
    static class BenchConfig {
        @Bean
        AnimalRepository animalRepository() {
            AnimalRepository repo = mock(AnimalRepository.class);
            Albergue alb = Albergue.builder().id(UUID.randomUUID()).nombre("Albergue Miraflores").build();
            List<Animal> seed = List.of(
                    Animal.builder()
                            .id(UUID.randomUUID())
                            .nombre("Rocky")
                            .especie(EspecieAnimal.CANINO)
                            .edadEstimada("3 años")
                            .peso(new BigDecimal("14.5"))
                            .nivelEnergia(NivelEnergia.MEDIO)
                            .aptoDepartamento(true)
                            .estado(EstadoAnimal.EN_CATALOGO)
                            .fotoPerfilUrl("https://rescuelink.org/rocky.jpg")
                            .albergue(alb)
                            .build()
            );

            when(repo.findByEstado(EstadoAnimal.EN_CATALOGO)).thenAnswer(inv -> {
                DB_CALL_COUNTER.incrementAndGet();
                // Simula latencia de red/disco de consulta SQL remota (12 ms)
                Thread.sleep(12);
                return seed;
            });
            return repo;
        }

        @Bean
        AnimalService animalService(AnimalRepository animalRepository) {
            return new AnimalService(animalRepository);
        }
    }

    @Autowired
    private AnimalService animalService;

    @Autowired
    private AnimalRepository animalRepository;

    @Autowired
    private CacheManager cacheManager;

    @Test
    @DisplayName("Evalúa p50, p95, p99 y Throughput (RPS) con 500 peticiones en 50 hilos concurrentes")
    void debeReducirLatenciaP95YMultiplicarCapacidadRpsConCaffeineCache() throws Exception {
        cacheManager.getCache(CacheConfig.CACHE_CATALOGO).clear();
        DB_CALL_COUNTER.set(0);

        final int totalRequests = 500;
        final int threads = 50;

        // 1. Escenario BASELINE (Sin caché: consulta directa al repositorio por cada request)
        List<Double> baselineLatenciesMs = new ArrayList<>(totalRequests);
        long baseStartNs = System.nanoTime();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Double>> tasks = new ArrayList<>();
            for (int i = 0; i < totalRequests; i++) {
                tasks.add(() -> {
                    long t0 = System.nanoTime();
                    animalRepository.findByEstado(EstadoAnimal.EN_CATALOGO);
                    return (System.nanoTime() - t0) / 1_000_000.0;
                });
            }
            for (Future<Double> f : pool.invokeAll(tasks)) {
                baselineLatenciesMs.add(f.get());
            }
        }
        double baseTotalSec = (System.nanoTime() - baseStartNs) / 1_000_000_000.0;
        Collections.sort(baselineLatenciesMs);
        double baseP50 = percentile(baselineLatenciesMs, 50);
        double baseP95 = percentile(baselineLatenciesMs, 95);
        double baseRps = totalRequests / baseTotalSec;

        // 2. Escenario OPTIMIZADO (Con Spring Cache + Caffeine activo)
        DB_CALL_COUNTER.set(0);
        animalService.obtenerCatalogoAdopcion(); // Warm-up inicial

        List<Double> cachedLatenciesMs = new ArrayList<>(totalRequests);
        long optStartNs = System.nanoTime();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Double>> tasks = new ArrayList<>();
            for (int i = 0; i < totalRequests; i++) {
                tasks.add(() -> {
                    long t0 = System.nanoTime();
                    animalService.obtenerCatalogoAdopcion();
                    return (System.nanoTime() - t0) / 1_000_000.0;
                });
            }
            for (Future<Double> f : pool.invokeAll(tasks)) {
                cachedLatenciesMs.add(f.get());
            }
        }
        double optTotalSec = Math.max(0.0001, (System.nanoTime() - optStartNs) / 1_000_000_000.0);
        Collections.sort(cachedLatenciesMs);
        double optP50 = percentile(cachedLatenciesMs, 50);
        double optP95 = percentile(cachedLatenciesMs, 95);
        double optP99 = percentile(cachedLatenciesMs, 99);
        double optRps = totalRequests / optTotalSec;

        System.out.printf(
                "[BENCHMARK-ISO25010] BASELINE (Sin Cache): p50=%.2f ms, p95=%.2f ms, RPS=%.1f req/s%n",
                baseP50, baseP95, baseRps
        );
        System.out.printf(
                "[BENCHMARK-ISO25010] OPTIMIZADO (Caffeine): p50=%.3f ms, p95=%.3f ms, p99=%.3f ms, RPS=%.1f req/s, DB Hits=%d/501%n",
                optP50, optP95, optP99, optRps, DB_CALL_COUNTER.get()
        );

        assertThat(DB_CALL_COUNTER.get()).isEqualTo(1);
        assertThat(optP95).isLessThan(baseP95);
        assertThat(optP95).isLessThan(50.0);
        assertThat(optRps).isGreaterThan(150.0);
    }

    private static double percentile(List<Double> sortedValues, int percentile) {
        int index = (int) Math.ceil((percentile / 100.0) * sortedValues.size()) - 1;
        return sortedValues.get(Math.max(0, Math.min(index, sortedValues.size() - 1)));
    }
}
