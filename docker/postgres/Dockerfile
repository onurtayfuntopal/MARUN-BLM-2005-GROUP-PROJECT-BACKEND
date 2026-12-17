# Projenin PostgreSQL imajı. Sürüm src/test/java/com/marun/hotel/TestcontainersConfiguration.java ile aynı olmalı.
# Tablolar ve eklentiler bu imajda değil, uygulamanın Flyway migration'larıyla oluşur.
FROM postgres:17.12-alpine3.23

HEALTHCHECK --interval=5s --timeout=3s --start-period=10s --retries=10 \
    CMD pg_isready -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" || exit 1
