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

/**
 * 对象存储客户端契约（桶：zhixing-sources 私有知识库桶 / zhixing-assets 公共读资产桶）。
 */
public interface ObjectStorageClient {

    /** 上传对象（覆盖）。 */
    void putObject(String bucket, String key, byte[] content, String contentType);

    /** 读取对象字节。 */
    byte[] getObject(String bucket, String key);

    /** 删除单个对象。 */
    void deleteObject(String bucket, String key);

    /** 按前缀批量删除对象（目录隔离清理）。 */
    void deleteByPrefix(String bucket, String prefix);

    /** 桶是否存在。 */
    boolean bucketExists(String bucket);

    /** 创建桶（幂等）。 */
    void createBucket(String bucket);

    /** 对象的公开访问 URL（public-url 优先，回退 endpoint 拼接）。 */
    String publicUrl(String bucket, String key);
}
