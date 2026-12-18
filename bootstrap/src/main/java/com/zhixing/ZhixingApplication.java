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

package com.zhixing;

import com.mzt.logapi.starter.annotation.EnableLogRecord;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableLogRecord(tenant = "zhixing", proxyTargetClass = true)
@MapperScan(basePackages = {
        "com.zhixing.rag.dao.mapper",
        "com.zhixing.ingestion.dao.mapper",
        "com.zhixing.knowledge.dao.mapper",
        "com.zhixing.user.dao.mapper",
        "com.zhixing.audit.dao.mapper"
})
public class ZhixingApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZhixingApplication.class, args);
    }
}
