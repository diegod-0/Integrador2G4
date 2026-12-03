package org.rescuelink.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * Configuración de caché en memoria de baja latencia con Caffeine (ISO/IEC 25010 Eficiencia de Desempeño).
 * Reduce drásticamente el tiempo de respuesta (p95 < 50ms) y descarga lecturas repetitivas sobre PostgreSQL.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String CACHE_CATALOGO = "catalogoAnimales";
    public static final String CACHE_DIRECTORIO_ALBERGUES = "directorioAlbergues";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager(
                CACHE_CATALOGO,
                CACHE_DIRECTORIO_ALBERGUES
        );
        manager.setCaffeine(Caffeine.newBuilder()
                .initialCapacity(32)
                .maximumSize(500)
                .expireAfterWrite(60, TimeUnit.SECONDS)
                .recordStats());
        return manager;
    }
}
