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

import java.io.ByteArrayInputStream;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.ListObjectsRequest;
import com.zhixing.rag.config.RagStorageProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * 阿里云 OSS 对象存储客户端（rag.storage.type=oss）。
 */
@Slf4j
public class OssObjectStorageClient implements ObjectStorageClient {

    private final RagStorageProperties properties;
    private final OSS ossClient;

    public OssObjectStorageClient(RagStorageProperties properties) {
        this.properties = properties;
        RagStorageProperties.Oss oss = properties.getOss();
        this.ossClient = new OSSClientBuilder().build(oss.getEndpoint(), oss.getAccessKey(), oss.getSecretKey());
    }

    @Override
    public void putObject(String bucket, String key, byte[] content, String contentType) {
        ossClient.putObject(bucket, key, new ByteArrayInputStream(content));
    }

    @Override
    public byte[] getObject(String bucket, String key) {
        try (java.io.InputStream in = ossClient.getObject(bucket, key).getObjectContent()) {
            return in.readAllBytes();
        } catch (Exception ex) {
            throw new IllegalStateException("OSS 读取失败: " + key, ex);
        }
    }

    @Override
    public void deleteObject(String bucket, String key) {
        ossClient.deleteObject(bucket, key);
    }

    @Override
    public void deleteByPrefix(String bucket, String prefix) {
        ListObjectsRequest request = new ListObjectsRequest(bucket);
        request.setPrefix(prefix);
        ossClient.listObjects(request).getObjectSummaries()
                .forEach(summary -> ossClient.deleteObject(bucket, summary.getKey()));
    }

    @Override
    public boolean bucketExists(String bucket) {
        return ossClient.doesBucketExist(bucket);
    }

    @Override
    public void createBucket(String bucket) {
        if (!bucketExists(bucket)) {
            ossClient.createBucket(bucket);
            log.info("OSS 桶已创建: {}", bucket);
        }
    }

    @Override
    public String publicUrl(String bucket, String key) {
        RagStorageProperties.Oss oss = properties.getOss();
        String publicUrl = oss.getPublicUrl();
        if (publicUrl != null && !publicUrl.isBlank()) {
            return publicUrl + "/" + key;
        }
        String endpoint = oss.getEndpoint().replace("https://", "").replace("http://", "");
        return "https://" + bucket + "." + endpoint + "/" + key;
    }
}
