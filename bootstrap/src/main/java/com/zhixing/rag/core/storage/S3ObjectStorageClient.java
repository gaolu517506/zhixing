/*
 * Copyright 2026 the zhixing authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.zhixing.rag.core.storage;

import java.net.URI;

import com.zhixing.rag.config.RagStorageProperties;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * S3 兼容对象存储客户端（rag.storage.type=s3：rustfs/minio）：AWS SDK v2 + path-style 支持。
 */
@Slf4j
public class S3ObjectStorageClient implements ObjectStorageClient {

    private final RagStorageProperties properties;
    private final S3Client s3Client;

    public S3ObjectStorageClient(RagStorageProperties properties) {
        this.properties = properties;
        RagStorageProperties.S3 s3 = properties.getS3();
        S3ClientBuilder builder = S3Client.builder()
                .endpointOverride(URI.create(s3.getEndpoint()))
                .region(Region.of(s3.getRegion() == null ? "us-east-1" : s3.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3.getAccessKey(), s3.getSecretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(Boolean.TRUE.equals(s3.getPathStyle()))
                        .build());
        this.s3Client = builder.build();
    }

    @Override
    public void putObject(String bucket, String key, byte[] content, String contentType) {
        PutObjectRequest.Builder builder = PutObjectRequest.builder().bucket(bucket).key(key);
        if (contentType != null && !contentType.isBlank()) {
            builder.contentType(contentType);
        }
        s3Client.putObject(builder.build(), RequestBody.fromBytes(content));
    }

    @Override
    public byte[] getObject(String bucket, String key) {
        try (java.io.InputStream in = s3Client.getObject(
                GetObjectRequest.builder().bucket(bucket).key(key).build())) {
            return in.readAllBytes();
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("S3 读取失败: " + key, ex);
        }
    }

    @Override
    public void deleteObject(String bucket, String key) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    @Override
    public void deleteByPrefix(String bucket, String prefix) {
        s3Client.listObjectsV2(ListObjectsV2Request.builder().bucket(bucket).prefix(prefix).build())
                .contents().forEach(item -> s3Client.deleteObject(
                        DeleteObjectRequest.builder().bucket(bucket).key(item.key()).build()));
    }

    @Override
    public boolean bucketExists(String bucket) {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            return true;
        } catch (S3Exception ex) {
            return false;
        }
    }

    @Override
    public void createBucket(String bucket) {
        if (!bucketExists(bucket)) {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            log.info("S3 桶已创建: {}", bucket);
        }
    }

    @Override
    public String publicUrl(String bucket, String key) {
        RagStorageProperties.S3 s3 = properties.getS3();
        String base = s3.getPublicUrl() == null || s3.getPublicUrl().isBlank()
                ? s3.getEndpoint() : s3.getPublicUrl();
        return base + "/" + bucket + "/" + key;
    }
}
