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

package com.zhixing.core.parser.mineru;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.springframework.stereotype.Component;

/**
 * MinerU 结果解包器：解压结果 zip，抽取 markdown 正文与图片资产路径清单。
 */
@Component
public class MinerUResultUnpacker {

    /**
     * 解包结果 zip。
     *
     * @return Unpacked 产物（markdown 全文 + 图片相对路径列表）
     */
    public Unpacked unpack(byte[] zipBytes) {
        String markdown = null;
        List<String> imagePaths = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.endsWith(".md")) {
                    markdown = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                } else if (name.matches(".*\\.(png|jpg|jpeg|svg)$")) {
                    imagePaths.add(name);
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("MinerU 结果解包失败: " + ex.getMessage(), ex);
        }
        if (markdown == null) {
            throw new IllegalStateException("MinerU 结果 zip 中未找到 markdown 正文");
        }
        return new Unpacked(markdown, imagePaths);
    }

    /**
     * 解包产物。
     */
    public record Unpacked(String markdown, List<String> imagePaths) {
    }
}
