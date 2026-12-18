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

package com.zhixing.infra.vlm;

/**
 * 图生文服务门面：图片解析/多模态描述入口（富文档入库图片理解、图片问答地基）。
 */
public interface VlmService {

    /**
     * 图生文：按提示词描述/回答图片内容。
     *
     * @param prompt 提示词（描述要求/提问）
     * @param imageUrl 图片地址（http(s) URL 或 data URL）
     * @return 模型生成的描述/回答文本
     * @throws com.zhixing.framework.exception.RemoteException 全部候选不可用
     */
    String describe(String prompt, String imageUrl);
}
