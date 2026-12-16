package com.marun.hotel.storage;

import static org.assertj.core.api.Assertions.assertThat;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketPolicyArgs;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Kaynak koddan derlenen MinIO imajının Java SDK ile çalıştığını doğrular. */
@Testcontainers
class MinioImageTests {

    /** Önce derlenmeli: docker compose build minio */
    private static final String IMAGE = "marun-hotel/minio:RELEASE.2025-10-15T17-29-55Z";
    private static final String ACCESS_KEY = "test-access";
    private static final String SECRET_KEY = "test-secret-key";
    private static final String BUCKET = "test-media";

    @Container
    private static final GenericContainer<?> MINIO = new GenericContainer<>(IMAGE)
            .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
            .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

    @Test
    void storesServesPubliclyAndDeletes() throws Exception {
        String endpoint = "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000);
        MinioClient client = MinioClient.builder().endpoint(endpoint).credentials(ACCESS_KEY, SECRET_KEY).build();
        byte[] content = "görsel".getBytes(StandardCharsets.UTF_8);
        String objectUrl = endpoint + "/" + BUCKET + "/hotels/1/test.txt";

        client.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
        assertThat(client.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())).isTrue();
        client.putObject(PutObjectArgs.builder().bucket(BUCKET).object("hotels/1/test.txt")
                .stream(new ByteArrayInputStream(content), (long) content.length, -1L)
                .contentType("text/plain").build());
        assertThat(get(objectUrl).statusCode()).as("politika yokken okunamaz").isEqualTo(403);

        client.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(BUCKET).config("""
                {"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"AWS":["*"]},
                "Action":["s3:GetObject"],"Resource":["arn:aws:s3:::%s/*"]}]}
                """.formatted(BUCKET)).build());
        HttpResponse<byte[]> response = get(objectUrl);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(content);
        assertThat(get(endpoint + "/" + BUCKET).statusCode()).as("listeleme kapalı").isEqualTo(403);

        client.removeObject(RemoveObjectArgs.builder().bucket(BUCKET).object("hotels/1/test.txt").build());
        assertThat(get(objectUrl).statusCode()).isNotEqualTo(200);
    }

    private static HttpResponse<byte[]> get(String url) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }
}
