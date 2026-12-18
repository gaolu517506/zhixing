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

package com.zhixing.knowledge.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Date;
import java.util.List;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.zhixing.framework.database.MyMetaObjectHandler;
import com.zhixing.ingestion.dao.entity.IngestionPipelineNodeDO;
import com.zhixing.ingestion.dao.entity.IngestionTaskDO;
import com.zhixing.ingestion.dao.mapper.IngestionPipelineNodeMapper;
import com.zhixing.ingestion.dao.mapper.IngestionTaskMapper;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentChunkLogDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentChunkLogMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.rag.dao.entity.IntentNodeDO;
import com.zhixing.rag.dao.mapper.IntentNodeMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.logging.stdout.StdOutImpl;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mapper CRUD 直连真实库（zhixing-pg-t9，宿主端口 5433）：
 * 断言雪花 ASSIGN_ID、FieldFill 时间填充、@TableLogic 逻辑删除语义与
 * 4 张本轨 JSONB 表（t_knowledge_document / t_ingestion_pipeline_node /
 * t_ingestion_task / t_intent_node）经 TypeHandler 的真实往返（读出非 null）；
 * 无 deleted 列的日志表验证物理删除。测试数据按 st3-test- 前缀隔离并在结束时物理清理。
 */
class MapperCrudRealDbTest {

    private static final String MARKER_PREFIX = "st3-test-";

    private static HikariDataSource dataSource;
    private static SqlSessionFactory sqlSessionFactory;

    @BeforeAll
    static void setUp() throws Exception {
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl("jdbc:postgresql://127.0.0.1:5433/zhixing?client_encoding=UTF8");
        hikariConfig.setUsername("postgres");
        hikariConfig.setPassword("postgres");
        hikariConfig.setMaximumPoolSize(2);
        hikariConfig.setPoolName("St3CrudTestPool");
        dataSource = new HikariDataSource(hikariConfig);

        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setTransactionFactory(new JdbcTransactionFactory());
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setLogImpl(StdOutImpl.class);
        factoryBean.setConfiguration(configuration);
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setMetaObjectHandler(new MyMetaObjectHandler());
        factoryBean.setGlobalConfig(globalConfig);
        factoryBean.afterPropertiesSet();
        sqlSessionFactory = factoryBean.getObject();

        sqlSessionFactory.getConfiguration().addMapper(KnowledgeBaseMapper.class);
        sqlSessionFactory.getConfiguration().addMapper(KnowledgeDocumentMapper.class);
        sqlSessionFactory.getConfiguration().addMapper(KnowledgeDocumentChunkLogMapper.class);
        sqlSessionFactory.getConfiguration().addMapper(IngestionPipelineNodeMapper.class);
        sqlSessionFactory.getConfiguration().addMapper(IngestionTaskMapper.class);
        sqlSessionFactory.getConfiguration().addMapper(IntentNodeMapper.class);
    }

    @AfterAll
    static void cleanUp() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM t_knowledge_base WHERE collection_name LIKE 'st3-test-%'");
            statement.executeUpdate("DELETE FROM t_knowledge_document WHERE doc_name LIKE 'st3-test-%'");
            statement.executeUpdate("DELETE FROM t_knowledge_document_chunk_log WHERE doc_id LIKE 'st3-test-%'");
            statement.executeUpdate("DELETE FROM t_ingestion_pipeline_node WHERE node_id LIKE 'st3-test-%'");
            statement.executeUpdate("DELETE FROM t_ingestion_task WHERE source_file_name LIKE 'st3-test-%'");
            statement.executeUpdate("DELETE FROM t_intent_node WHERE intent_code LIKE 'st3-test-%'");
        }
        dataSource.close();
    }

    @Test
    @DisplayName("KnowledgeBaseMapper：insert 雪花 ID + FieldFill + 逻辑删除语义")
    void knowledgeBaseCrudAndLogicDelete() throws SQLException {
        String id;
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            KnowledgeBaseMapper mapper = session.getMapper(KnowledgeBaseMapper.class);
            KnowledgeBaseDO entity = KnowledgeBaseDO.builder()
                    .name(MARKER_PREFIX + "知识库")
                    .embeddingModel("qwen-emb-8b")
                    .collectionName(MARKER_PREFIX + "collection")
                    .createdBy("tester")
                    .build();
            assertThat(mapper.insert(entity)).isEqualTo(1);

            id = entity.getId();
            assertThat(id).isNotBlank().containsOnlyDigits();

            KnowledgeBaseDO loaded = mapper.selectById(id);
            assertThat(loaded).isNotNull();
            assertThat(loaded.getCollectionName()).isEqualTo(MARKER_PREFIX + "collection");

            loaded.setName(MARKER_PREFIX + "知识库-改");
            assertThat(mapper.updateById(loaded)).isEqualTo(1);
            KnowledgeBaseDO reloaded = mapper.selectById(id);
            assertThat(reloaded.getName()).isEqualTo(MARKER_PREFIX + "知识库-改");
            assertThat(reloaded.getUpdateTime()).isNotNull();

            assertThat(mapper.deleteById(id)).isEqualTo(1);
            assertThat(mapper.selectById(id)).isNull();
        }
        assertThat(selectKnowledgeBaseById(id)).isTrue();
    }

    @Test
    @DisplayName("KnowledgeDocumentMapper：ingestion_spec JSONB 真实往返（读出非 null）")
    void knowledgeDocumentJsonbRoundTrip() throws SQLException {
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            KnowledgeDocumentMapper mapper = session.getMapper(KnowledgeDocumentMapper.class);
            String spec = "{\"parse_profile\":\"standard\",\"chunk_budget\":{\"max_chars\":1000}}";
            KnowledgeDocumentDO entity = KnowledgeDocumentDO.builder()
                    .kbId("st3-kb")
                    .docName(MARKER_PREFIX + "文档.pdf")
                    .fileUrl("/bucket/st3-test-doc.pdf")
                    .fileType("pdf")
                    .processMode("pipeline")
                    .status("pending")
                    .sourceType("file")
                    .ingestionSpec(spec)
                    .createdBy("tester")
                    .build();
            assertThat(mapper.insert(entity)).isEqualTo(1);

            KnowledgeDocumentDO loaded = mapper.selectById(entity.getId());
            assertThat(loaded).isNotNull();
            assertThat(loaded.getIngestionSpec()).as("ingestion_spec 读出非 null").isNotNull();
            JSONObject specJson = JSONUtil.parseObj(loaded.getIngestionSpec());
            assertThat(specJson.getStr("parse_profile")).isEqualTo("standard");
            assertThat(specJson.getJSONObject("chunk_budget").getInt("max_chars")).isEqualTo(1000);
        }
        assertThat(selectDocumentExistsByDocName()).isTrue();
    }

    @Test
    @DisplayName("KnowledgeDocumentChunkLogMapper：无 deleted 列的表走物理删除")
    void chunkLogPhysicalDelete() throws SQLException {
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            KnowledgeDocumentChunkLogMapper mapper = session.getMapper(KnowledgeDocumentChunkLogMapper.class);
            KnowledgeDocumentChunkLogDO entity = KnowledgeDocumentChunkLogDO.builder()
                    .docId(MARKER_PREFIX + "doc")
                    .status("success")
                    .processMode("chunk")
                    .parseProfile("standard")
                    .extractDuration(100L)
                    .chunkDuration(200L)
                    .embedDuration(300L)
                    .persistDuration(400L)
                    .totalDuration(1000L)
                    .chunkCount(3)
                    .startTime(new Date())
                    .endTime(new Date())
                    .build();
            assertThat(mapper.insert(entity)).isEqualTo(1);
            assertThat(entity.getCreateTime()).isNotNull();

            assertThat(mapper.deleteById(entity.getId())).isEqualTo(1);
            assertThat(mapper.selectById(entity.getId())).isNull();
        }
        assertThat(selectChunkLogExistsByDocId()).isFalse();
    }

    @Test
    @DisplayName("IngestionPipelineNodeMapper：settings_json / condition_json 双 JSONB 往返")
    void ingestionPipelineNodeJsonbRoundTrip() throws SQLException {
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            IngestionPipelineNodeMapper mapper = session.getMapper(IngestionPipelineNodeMapper.class);
            String settings = "{\"chunk_size\":512,\"overlap\":50}";
            String condition = "{\"when\":\"always\"}";
            IngestionPipelineNodeDO entity = IngestionPipelineNodeDO.builder()
                    .pipelineId("st3-pipeline")
                    .nodeId(MARKER_PREFIX + "node")
                    .nodeType("parse")
                    .settingsJson(settings)
                    .conditionJson(condition)
                    .createdBy("tester")
                    .build();
            assertThat(mapper.insert(entity)).isEqualTo(1);

            IngestionPipelineNodeDO loaded = mapper.selectById(entity.getId());
            assertThat(loaded).isNotNull();
            assertThat(loaded.getSettingsJson()).as("settings_json 读出非 null").isNotNull();
            JSONObject settingsJson = JSONUtil.parseObj(loaded.getSettingsJson());
            assertThat(settingsJson.getInt("chunk_size")).isEqualTo(512);
            assertThat(settingsJson.getInt("overlap")).isEqualTo(50);
            assertThat(loaded.getConditionJson()).as("condition_json 读出非 null").isNotNull();
            assertThat(JSONUtil.parseObj(loaded.getConditionJson()).getStr("when")).isEqualTo("always");
        }
        assertThat(selectPipelineNodeExistsByNodeId()).isTrue();
    }

    @Test
    @DisplayName("IngestionTaskMapper：logs_json / metadata_json 双 JSONB 往返")
    void ingestionTaskJsonbRoundTrip() throws SQLException {
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            IngestionTaskMapper mapper = session.getMapper(IngestionTaskMapper.class);
            String logs = "[{\"node\":\"parse\",\"ms\":120}]";
            String metadata = "{\"retry\":1}";
            IngestionTaskDO entity = IngestionTaskDO.builder()
                    .pipelineId("st3-pipeline")
                    .sourceType("file")
                    .sourceLocation("/bucket/src.pdf")
                    .sourceFileName(MARKER_PREFIX + "src.pdf")
                    .status("running")
                    .logsJson(logs)
                    .metadataJson(metadata)
                    .createdBy("tester")
                    .build();
            assertThat(mapper.insert(entity)).isEqualTo(1);

            IngestionTaskDO loaded = mapper.selectById(entity.getId());
            assertThat(loaded).isNotNull();
            assertThat(loaded.getLogsJson()).as("logs_json 读出非 null").isNotNull();
            assertThat(JSONUtil.parseArray(loaded.getLogsJson()).toList(cn.hutool.json.JSONObject.class))
                    .extracting(node -> node.getStr("node")).containsExactly("parse");
            assertThat(loaded.getMetadataJson()).as("metadata_json 读出非 null").isNotNull();
            assertThat(JSONUtil.parseObj(loaded.getMetadataJson()).getInt("retry")).isEqualTo(1);
        }
        assertThat(selectTaskExistsByFileName()).isTrue();
    }

    @Test
    @DisplayName("IntentNodeMapper：collection_names List<String> JSONB 往返 + 逻辑删除")
    void intentNodeCollectionNamesRoundTrip() throws SQLException {
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            IntentNodeMapper mapper = session.getMapper(IntentNodeMapper.class);
            IntentNodeDO entity = IntentNodeDO.builder()
                    .intentCode(MARKER_PREFIX + "intent")
                    .name("测试意图")
                    .level(2)
                    .parentCode("st3-domain-1")
                    .collectionNames(List.of("st3-collection-a", "st3-collection-b"))
                    .topK(5)
                    .kind(0)
                    .sortOrder(1)
                    .enabled(1)
                    .createBy("tester")
                    .build();
            assertThat(mapper.insert(entity)).isEqualTo(1);

            IntentNodeDO loaded = mapper.selectById(entity.getId());
            assertThat(loaded).isNotNull();
            assertThat(loaded.getDeleted()).as("DB 读回逻辑删除位 0").isZero();
            assertThat(loaded.getCollectionNames()).as("collection_names 读出非 null").isNotNull();
            assertThat(loaded.getCollectionNames()).containsExactly("st3-collection-a", "st3-collection-b");

            assertThat(mapper.deleteById(entity.getId())).isEqualTo(1);
            assertThat(mapper.selectById(entity.getId())).isNull();
        }
        assertThat(selectIntentNodeExistsByIntentCode()).isTrue();
    }

    private static boolean selectKnowledgeBaseById(String id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement("SELECT 1 FROM t_knowledge_base WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet resultSet = ps.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean selectDocumentExistsByDocName() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT 1 FROM t_knowledge_document WHERE doc_name = 'st3-test-文档.pdf'")) {
            try (ResultSet resultSet = ps.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean selectChunkLogExistsByDocId() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT 1 FROM t_knowledge_document_chunk_log WHERE doc_id = 'st3-test-doc'")) {
            try (ResultSet resultSet = ps.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean selectPipelineNodeExistsByNodeId() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT 1 FROM t_ingestion_pipeline_node WHERE node_id = 'st3-test-node'")) {
            try (ResultSet resultSet = ps.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean selectTaskExistsByFileName() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT 1 FROM t_ingestion_task WHERE source_file_name = 'st3-test-src.pdf'")) {
            try (ResultSet resultSet = ps.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean selectIntentNodeExistsByIntentCode() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT 1 FROM t_intent_node WHERE intent_code = 'st3-test-intent'")) {
            try (ResultSet resultSet = ps.executeQuery()) {
                return resultSet.next();
            }
        }
    }
}
