package com.marun.hotel.storage;

import com.marun.hotel.domain.media.FileStorage;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketPolicyArgs;
import java.io.InputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * {@link FileStorage}'ın MinIO uygulaması. Uygulama açılırken bucket'ı hazırlar: yoksa oluşturur ve
 * yalnızca nesne okumaya izin veren politikayı uygular. Listeleme ve yazma herkese kapalıdır.
 */
@Component
class MinioFileStorage implements FileStorage, ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MinioFileStorage.class);

    /** Herkes nesneleri okuyabilir; bucket'ı listeleyemez, yazamaz, silemez. */
    private static final String PUBLIC_READ_POLICY = """
            {
              "Version": "2012-10-17",
              "Statement": [{
                "Effect": "Allow",
                "Principal": {"AWS": ["*"]},
                "Action": ["s3:GetObject"],
                "Resource": ["arn:aws:s3:::%s/*"]
              }]
            }
            """;

    private final MinioClient client;
    private final StorageProperties properties;

    MinioFileStorage(MinioClient client, StorageProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String bucket = properties.bucket();
        try {
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("MinIO bucket oluşturuldu: {}", bucket);
            }
            client.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(bucket)
                    .config(PUBLIC_READ_POLICY.formatted(bucket)).build());
        } catch (Exception e) {
            throw new StorageException("MinIO bucket hazırlanamadı: " + bucket + " (" + properties.endpoint() + ")", e);
        }
    }

    @Override
    public void store(String objectKey, InputStream content, long sizeBytes, String contentType) {
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectKey)
                    .stream(content, sizeBytes, -1L)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            throw new StorageException("Dosya kaydedilemedi: " + objectKey, e);
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(properties.bucket()).object(objectKey).build());
        } catch (Exception e) {
            throw new StorageException("Dosya silinemedi: " + objectKey, e);
        }
    }

    @Override
    public String publicUrl(String objectKey) {
        String base = properties.publicBaseUrl().toString();
        return (base.endsWith("/") ? base : base + "/") + properties.bucket() + "/" + objectKey;
    }
}
