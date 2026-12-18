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

package com.zhixing.infra.embedding;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.zhixing.framework.exception.RemoteException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenAI 兼容嵌入响应解析函数断言（IA-4 票面点名：解析函数）——
 * data[].embedding 按 index 归位、结构不符/非法 JSON fail-fast 抛 RemoteException。
 */
class AbstractOpenAIStyleEmbeddingClientTest {

    @Test
    void parseShouldExtractVectorsInOrder() {
        String body = "{\"data\":["
                + "{\"index\":0,\"embedding\":[0.1,0.2,0.3]},"
                + "{\"index\":1,\"embedding\":[0.4,0.5,0.6]}],"
                + "\"usage\":{\"prompt_tokens\":10}}";
        List<float[]> vectors = AbstractOpenAIStyleEmbeddingClient.parseEmbeddings(body);
        assertEquals(2, vectors.size());
        assertArrayEquals(new float[] {0.1f, 0.2f, 0.3f}, vectors.get(0));
        assertArrayEquals(new float[] {0.4f, 0.5f, 0.6f}, vectors.get(1));
    }

    @Test
    void parseShouldRejectMissingDataArray() {
        RemoteException error = assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("{\"object\":\"list\"}"));
        assertTrue(error.getMessage().contains("data"));
    }

    @Test
    void parseShouldRejectEmptyData() {
        assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("{\"data\":[]}"));
    }

    @Test
    void parseShouldRejectMissingEmbeddingField() {
        assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("{\"data\":[{\"index\":0}]}"));
    }

    @Test
    void parseShouldRejectMalformedJson() {
        assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("not-a-json"));
    }
}
