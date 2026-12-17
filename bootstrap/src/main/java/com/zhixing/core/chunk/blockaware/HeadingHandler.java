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

package com.zhixing.core.chunk.blockaware;

import java.util.ArrayDeque;
import java.util.Deque;

import com.zhixing.core.parser.model.HeadingBlock;

import org.springframework.stereotype.Component;

/**
 * 标题层级状态机：遇 HeadingBlock 更新章节路径栈（同层替换、高层回退、低层入栈），
 * 供后续块的 headingPath 元数据与「同标题聚拢」语义使用。
 */
@Component
public class HeadingHandler {

    private final Deque<String> pathStack = new ArrayDeque<>();

    /**
     * 处理标题块，更新路径；返回更新后的路径串。
     */
    public String onHeading(HeadingBlock heading) {
        int level = heading.getLevel() == null ? 1 : heading.getLevel();
        while (pathStack.size() >= level) {
            pathStack.pollLast();
        }
        pathStack.offerLast(heading.getText());
        return currentPath();
    }

    /**
     * 当前章节路径（层级 / 拼接）。
     */
    public String currentPath() {
        return String.join(" / ", pathStack);
    }

    /**
     * 重置（新文档开始）。
     */
    public void reset() {
        pathStack.clear();
    }
}
