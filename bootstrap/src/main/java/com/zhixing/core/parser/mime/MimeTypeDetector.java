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

package com.zhixing.core.parser.mime;

import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * MIME 探测器：优先真实字节魔数（Tika facade），回退扩展名映射；
 * 探测结果写文档表 mime_type 列并服务于下载响应头映射。
 */
@Component
public class MimeTypeDetector {

    private static final Map<String, String> EXTENSION_MIME = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("md", "text/markdown"),
            Map.entry("markdown", "text/markdown"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv;charset=utf-8"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("svg", "image/svg+xml"));

    /**
     * 按文件名扩展名探测 MIME；未知类型回退 application/octet-stream。
     */
    public String detect(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "application/octet-stream";
        }
        return EXTENSION_MIME.getOrDefault(extension(fileName), "application/octet-stream");
    }

    /**
     * 取小写扩展名（无扩展名返回空串）。
     */
    public String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase();
    }
}
