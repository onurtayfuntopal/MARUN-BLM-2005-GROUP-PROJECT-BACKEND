# MinIO'nun hazır imajı artık yayınlanmadığı için sunucu kaynak koddan derlenir.
# Gerekçe: docs/phases/00-setup.md

FROM golang:1.24.13-alpine3.23 AS build

# RELEASE.2025-10-15T17-29-55Z
ARG MINIO_COMMIT=9e49d5e7a648f00e26f2246f4dc28e6b07f8c84a
ARG MINIO_VERSION=2025-10-15T17:29:55Z

ENV CGO_ENABLED=0 GOTOOLCHAIN=local MINIO_RELEASE=RELEASE

RUN apk add --no-cache git
WORKDIR /src

# Git commit hash'iyle indirildiği için farklı bir kaynak kod gelemez.
RUN git init -q . \
    && git fetch -q --depth 1 https://github.com/minio/minio.git "${MINIO_COMMIT}" \
    && git checkout -q FETCH_HEAD \
    && test "$(git rev-parse HEAD)" = "${MINIO_COMMIT}"

RUN go mod download
RUN go build -trimpath -tags kqueue \
    -ldflags "$(go run buildscripts/gen-ldflags.go "${MINIO_VERSION}")" \
    -o /out/minio .

FROM alpine:3.23

RUN apk add --no-cache ca-certificates \
    && addgroup -S minio \
    && adduser -S -G minio minio \
    && mkdir /data \
    && chown minio:minio /data

COPY --from=build /out/minio /usr/local/bin/minio
COPY --from=build /src/LICENSE /licenses/minio-LICENSE

USER minio
VOLUME /data
EXPOSE 9000 9001

HEALTHCHECK --interval=5s --timeout=3s --start-period=10s --retries=10 \
    CMD wget -q -O /dev/null http://127.0.0.1:9000/minio/health/live || exit 1

ENTRYPOINT ["minio"]
CMD ["server", "/data", "--console-address", ":9001"]
