package com.marun.hotel.storage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * MinIO bağlantısı.
 *
 * @param endpoint      backend'in MinIO'ya bağlandığı adres (Docker içinde {@code http://minio:9000})
 * @param publicBaseUrl tarayıcının görselleri okuduğu adres (yerelde {@code http://localhost:9000})
 */
@Validated
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(
        @NotNull URI endpoint,
        @NotBlank String accessKey,
        @NotBlank String secretKey,
        @NotBlank @Size(min = 3, max = 63) @Pattern(regexp = "[a-z0-9][a-z0-9.-]*[a-z0-9]") String bucket,
        @NotNull URI publicBaseUrl) {

    @Override
    public String toString() {
        return "StorageProperties[endpoint=" + endpoint + ", bucket=" + bucket + ", publicBaseUrl=" + publicBaseUrl
                + "]";
    }
}
