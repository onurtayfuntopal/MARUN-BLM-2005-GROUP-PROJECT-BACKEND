package com.marun.hotel;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Testler gerçek PostgreSQL ve MinIO ile çalışır. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** Önce derlenmeli: docker compose build minio */
    public static final String MINIO_IMAGE = "marun-hotel/minio:RELEASE.2025-10-15T17-29-55Z";
    private static final String MINIO_ACCESS_KEY = "test-access";
    private static final String MINIO_SECRET_KEY = "test-secret-key";

    /** Sürüm docker/postgres/Dockerfile ile aynı olmalı. */
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17.12-alpine3.23");
    }

    @Bean
    GenericContainer<?> minioContainer() {
        return new GenericContainer<>(MINIO_IMAGE)
                .withEnv("MINIO_ROOT_USER", MINIO_ACCESS_KEY)
                .withEnv("MINIO_ROOT_PASSWORD", MINIO_SECRET_KEY)
                .withExposedPorts(9000)
                .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));
    }

    /** Servisler zamanı bu saatten alır; testler ileri alabilir. */
    @Bean
    @Primary
    TestClock testClock() {
        return new TestClock();
    }

    /** Testlerde tarayıcı adresi ile backend adresi aynıdır: konteynerin dışarı açılan portu. */
    @Bean
    DynamicPropertyRegistrar minioProperties(GenericContainer<?> minioContainer) {
        return registry -> {
            String endpoint = "http://" + minioContainer.getHost() + ":" + minioContainer.getMappedPort(9000);
            registry.add("app.storage.endpoint", () -> endpoint);
            registry.add("app.storage.public-base-url", () -> endpoint);
            registry.add("app.storage.access-key", () -> MINIO_ACCESS_KEY);
            registry.add("app.storage.secret-key", () -> MINIO_SECRET_KEY);
            registry.add("app.storage.bucket", () -> "test-media");
            registry.add("app.security.jwt-secret", () -> "test-jwt-secret-only-for-tests-0123456789");
        };
    }
}
