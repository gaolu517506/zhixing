package com.zhixing.controller;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.TestAuth;
import com.zhixing.dao.entity.KbDocument;
import com.zhixing.dao.entity.KbKnowledgeBase;
import com.zhixing.dao.entity.KbMember;
import com.zhixing.dao.entity.Organization;
import com.zhixing.dao.entity.OrgMember;
import com.zhixing.dao.mapper.KbDocumentMapper;
import com.zhixing.dao.mapper.KbKnowledgeBaseMapper;
import com.zhixing.dao.mapper.KbMemberMapper;
import com.zhixing.dao.mapper.OrganizationMapper;
import com.zhixing.dao.mapper.OrgMemberMapper;
import com.zhixing.infra.storage.FileStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 文档写面收敛矩阵（F-13，T9-1 任务书 37 §3.9，02 §B9「org 归属只扩大可见范围，
 * 不授写权」裁决）：org 成员（非直属库成员）对 org 归属库 upload → 403；同一用户对
 * 其直属成员库 upload → 200；ALL 库普通用户（非成员）deleteDocument → 403，
 * 库 ADMIN → 200。上传判定走 requireKbWrite，删除提级 requireKbAdmin。
 */
@SpringBootTest(properties = {
        "zhixing.llm.providers.deepseek.base-url=http://127.0.0.1:1",
        "zhixing.llm.providers.zhipu.base-url=http://127.0.0.1:1",
        "zhixing.llm.chat.timeout-ms=2000",
        "zhixing.llm.chat.first-token-timeout-ms=1000",
        "zhixing.trace.enabled=false"
})
@AutoConfigureMockMvc
class KbDocumentWriteSurfaceMatrixTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.zhixing.dao.mapper.AuthUserMapper authUserMapper;

    @Autowired
    private com.zhixing.dao.mapper.AuthSessionMapper authSessionMapper;

    @Autowired
    private KbKnowledgeBaseMapper kbMapper;

    @Autowired
    private KbMemberMapper memberMapper;

    @Autowired
    private KbDocumentMapper docMapper;

    @Autowired
    private OrganizationMapper orgMapper;

    @Autowired
    private OrgMemberMapper orgMemberMapper;

    @Autowired
    private FileStorage fileStorage;

    private TestAuth.SeededUser orgMember;

    private TestAuth.SeededUser allKbAdmin;

    private TestAuth.SeededUser plainUser;

    private long orgId;

    private long orgKbId;

    private long directKbId;

    private long allKbId;

    private final List<TestAuth.SeededUser> seededUsers = new ArrayList<>();

    private final List<Long> kbIds = new ArrayList<>();

    private final List<Long> docIds = new ArrayList<>();

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        orgMember = TestAuth.seed(authUserMapper, authSessionMapper, "kbwrite-orgm-" + tag, "USER");
        allKbAdmin = TestAuth.seed(authUserMapper, authSessionMapper, "kbwrite-admin-" + tag, "USER");
        plainUser = TestAuth.seed(authUserMapper, authSessionMapper, "kbwrite-plain-" + tag, "USER");
        seededUsers.add(orgMember);
        seededUsers.add(allKbAdmin);
        seededUsers.add(plainUser);

        orgId = IdUtil.getSnowflakeNextId();
        Organization org = new Organization();
        org.setId(orgId);
        org.setName("写面矩阵组织-" + tag);
        org.setCreatedAt(LocalDateTime.now());
        orgMapper.insert(org);
        OrgMember membership = new OrgMember();
        membership.setOrgId(orgId);
        membership.setUserId(orgMember.id());
        membership.setRole("MEMBER");
        membership.setCreatedAt(LocalDateTime.now());
        orgMemberMapper.insert(membership);

        orgKbId = seedKb("写面矩阵-org归属库-" + tag, "PRIVATE", orgId);
        directKbId = seedKb("写面矩阵-直属库-" + tag, "PRIVATE", null);
        allKbId = seedKb("写面矩阵-ALL库-" + tag, "ALL", null);
        member(allKbId, allKbAdmin.id(), "ADMIN");
        // orgMember 是直属库的普通成员（写面放行对照单元格）
        member(directKbId, orgMember.id(), "MEMBER");
    }

    @AfterEach
    void cleanup() {
        for (TestAuth.SeededUser u : seededUsers) {
            TestAuth.cleanup(authUserMapper, authSessionMapper, u);
        }
        seededUsers.clear();
        for (Long docId : docIds) {
            docMapper.deleteById(docId);
            try {
                fileStorage.deleteDocDir(docId);
            } catch (Exception ignored) {
                // 磁盘清理失败不影响 DB 收尾
            }
        }
        docIds.clear();
        for (Long kbId : kbIds) {
            memberMapper.delete(new LambdaQueryWrapper<KbMember>().eq(KbMember::getKbId, kbId));
            kbMapper.deleteById(kbId);
        }
        kbIds.clear();
        orgMemberMapper.delete(new LambdaQueryWrapper<OrgMember>().eq(OrgMember::getOrgId, orgId));
        orgMapper.deleteById(orgId);
    }

    private long seedKb(String name, String visibility, Long kbOrgId) {
        KbKnowledgeBase kb = new KbKnowledgeBase();
        long id = IdUtil.getSnowflakeNextId();
        kb.setId(id);
        kb.setName(name);
        kb.setVisibility(visibility);
        kb.setOrgId(kbOrgId);
        kb.setCreatedAt(LocalDateTime.now());
        kbMapper.insert(kb);
        kbIds.add(id);
        return id;
    }

    private void member(long kbId, long userId, String role) {
        KbMember m = new KbMember();
        m.setKbId(kbId);
        m.setUserId(userId);
        m.setRole(role);
        m.setCreatedAt(LocalDateTime.now());
        memberMapper.insert(m);
    }

    private org.springframework.test.web.servlet.ResultActions upload(String bearer, long kbId, String content)
            throws Exception {
        return mockMvc.perform(multipart("/api/kb/" + kbId + "/documents")
                .file(new MockMultipartFile("file", "write-surface.txt", "text/plain",
                        content.getBytes(StandardCharsets.UTF_8)))
                .header("Authorization", bearer));
    }

    @Test
    void org成员_非直属_对org归属库上传_403() throws Exception {
        upload(TestAuth.bearer(orgMember), orgKbId, "org 扩面只读，不可上传")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0006"));
    }

    @Test
    void 同一org成员_对直属成员库上传_200() throws Exception {
        upload(TestAuth.bearer(orgMember), directKbId, "直属成员可写")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        KbDocument doc = docMapper.selectOne(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getKbId, directKbId));
        assertThat(doc).isNotNull();
        docIds.add(doc.getId());
    }

    @Test
    void ALL库_普通用户非成员_删除文档_403() throws Exception {
        upload(TestAuth.bearer(allKbAdmin), allKbId, "ALL库文档-" + System.nanoTime())
                .andExpect(status().isOk());
        KbDocument doc = docMapper.selectOne(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getKbId, allKbId));
        docIds.add(doc.getId());

        mockMvc.perform(delete("/api/documents/" + doc.getId())
                        .header("Authorization", TestAuth.bearer(plainUser)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0006"));
        assertThat(docMapper.selectById(doc.getId())).isNotNull();
    }

    @Test
    void ALL库_库ADMIN_删除文档_200() throws Exception {
        upload(TestAuth.bearer(allKbAdmin), allKbId, "ALL库文档-管理员删-" + System.nanoTime())
                .andExpect(status().isOk());
        KbDocument doc = docMapper.selectOne(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getKbId, allKbId));
        docIds.add(doc.getId());

        mockMvc.perform(delete("/api/documents/" + doc.getId())
                        .header("Authorization", TestAuth.bearer(allKbAdmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        assertThat(docMapper.selectById(doc.getId())).isNull();
    }
}
