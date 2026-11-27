package com.moyeo.service.member;

import com.moyeo.global.error.MoyeoException;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Component
public class S3MemberProfileImageStorage {

    static final String PREFIX = "member-profile-images/";
    private final String bucket;
    private final S3Client client;

    public S3MemberProfileImageStorage(
            @Value("${moyeo.member-profile-image.bucket:${MEMBER_PROFILE_IMAGE_S3_BUCKET:}}") String bucket,
            @Value("${AWS_REGION:ap-northeast-2}") String region
    ) {
        this.bucket = bucket;
        this.client = S3Client.builder().region(Region.of(region)).overrideConfiguration(config -> config
                .apiCallTimeout(Duration.ofSeconds(5))
                .apiCallAttemptTimeout(Duration.ofSeconds(3))).build();
    }

    void checkConfigured() {
        if (!StringUtils.hasText(bucket)) {
            throw unavailable();
        }
    }

    void put(String key, byte[] jpeg) {
        checkConfigured();
        try {
            client.putObject(request -> request.bucket(bucket).key(key).contentType("image/jpeg")
                    .cacheControl("private, no-store"), RequestBody.fromBytes(jpeg));
        } catch (SdkException exception) {
            throw unavailable();
        }
    }

    Optional<byte[]> get(String key) {
        checkConfigured();
        try {
            return Optional.of(client.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray());
        } catch (NoSuchKeyException exception) {
            return Optional.empty();
        } catch (SdkException exception) {
            throw unavailable();
        }
    }

    void delete(String key) {
        checkConfigured();
        try {
            client.deleteObject(request -> request.bucket(bucket).key(key));
        } catch (SdkException exception) {
            throw unavailable();
        }
    }

    List<String> listOlderKeys(Instant cutoff) {
        if (!StringUtils.hasText(bucket)) {
            return List.of();
        }
        try {
            return client.listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(bucket).prefix(PREFIX).build())
                    .contents().stream().filter(object -> object.lastModified().isBefore(cutoff))
                    .map(S3Object::key).toList();
        } catch (SdkException exception) {
            throw unavailable();
        }
    }

    @PreDestroy
    void close() {
        client.close();
    }

    private static MoyeoException unavailable() {
        return new MoyeoException(MemberProfileImageErrorCode.MEMBER_PROFILE_IMAGE_UNAVAILABLE);
    }
}
