package com.zhixing.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.common.BusinessException;
import com.zhixing.common.ErrorCode;
import com.zhixing.common.auth.AuthContext;
import com.zhixing.common.auth.CurrentUser;
import com.zhixing.dao.entity.KbKnowledgeBase;
import com.zhixing.dao.entity.KbMember;
import com.zhixing.dao.entity.OrgMember;
import com.zhixing.dao.mapper.KbKnowledgeBaseMapper;
import com.zhixing.dao.mapper.KbMemberMapper;
import com.zhixing.dao.mapper.OrgMemberMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 知识库权限判定单点实现（02-技术方案 §B2 + §B9，D14）。全项目唯一的权限语义：
 * controller 层零权限判断，用例在 service 入口调用本接口；无权限统一抛
 * {@link BusinessException}({@link ErrorCode#FORBIDDEN})，由全局异常处理器翻译为 A0006。
 *
 * <p>可见性语义（V4 + V6 组织扩展）：ALL 对任何登录用户开放；PRIVATE 判定链 =
 * 直属库成员 ∪ 系统管理员 ∪ <b>库归属组织的成员</b>（org 归属只扩大可见范围，
 * 不授库写权限——写语义由 requireKbWrite 的文档写面与 requireKbAdmin 的库管理面决定，
 * F-13 后行为与本注释精确一致）。判定读 {@link AuthContext}。
 */
@Service
public class PermissionServiceImpl implements PermissionService {

    private static final String VISIBILITY_ALL = "ALL";

    private static final String ROLE_KB_ADMIN = "ADMIN";

    private final KbKnowledgeBaseMapper kbMapper;

    private final KbMemberMapper memberMapper;

    private final OrgMemberMapper orgMemberMapper;

    public PermissionServiceImpl(KbKnowledgeBaseMapper kbMapper, KbMemberMapper memberMapper,
                                 OrgMemberMapper orgMemberMapper) {
        this.kbMapper = kbMapper;
        this.memberMapper = memberMapper;
        this.orgMemberMapper = orgMemberMapper;
    }

    @Override
    public void requireAccess(Long kbId) {
        KbKnowledgeBase kb = requireKb(kbId);
        CurrentUser user = AuthContext.current();
        if (VISIBILITY_ALL.equals(kb.getVisibility()) || user.isAdmin() || isMember(kbId, user.id())) {
            return;
        }
        // V6 组织扩展：库归属组织时，本组织成员可见（02 §B9 判定链；orgId null 走原直属语义）
        if (kb.getOrgId() != null && isOrgMember(kb.getOrgId(), user.id())) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "无权限访问该知识库");
    }

    @Override
    public void requireKbAdmin(Long kbId) {
        requireKb(kbId);
        CurrentUser user = AuthContext.current();
        if (user.isAdmin() || isKbAdmin(kbId, user.id())) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "仅库管理员可执行该操作");
    }

    /**
     * 文档写面判定（F-13，T9-1 lead 裁决——使行为与类注释「org 归属只扩大可见范围，
     * 不授库写权限」精确一致）：系统 ADMIN / 直属库成员放行；org 归属库的非直属成员
     * 一律拒绝（org 扩面只读，org 管理员也不豁免）；无归属的 ALL 库登录用户即可写；
     * PRIVATE 无归属非成员沿用 requireAccess 语义拒绝。
     */
    @Override
    public void requireKbWrite(Long kbId) {
        KbKnowledgeBase kb = requireKb(kbId);
        CurrentUser user = AuthContext.current();
        if (user.isAdmin() || isMember(kbId, user.id())) {
            return;
        }
        if (kb.getOrgId() != null) {
            // org 归属库：org 成员可见不可写，写语义只认直属库成员
            throw new BusinessException(ErrorCode.FORBIDDEN, "组织归属库仅直属库成员可写文档");
        }
        if (VISIBILITY_ALL.equals(kb.getVisibility())) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "无权限访问该知识库");
    }

    @Override
    public List<Long> accessibleKbIds() {
        // 02 §B2 字面口径：ALL ∪ 直属成员（系统 ADMIN 不例外，管理后台全量视图走 B7 专属端点）
        return kbMapper.selectAccessibleIds(AuthContext.current().id());
    }

    private KbKnowledgeBase requireKb(Long kbId) {
        KbKnowledgeBase kb = kbMapper.selectById(kbId);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        return kb;
    }

    private boolean isMember(Long kbId, Long userId) {
        return memberMapper.selectCount(new LambdaQueryWrapper<KbMember>()
                .eq(KbMember::getKbId, kbId)
                .eq(KbMember::getUserId, userId)) > 0;
    }

    private boolean isKbAdmin(Long kbId, Long userId) {
        return memberMapper.selectCount(new LambdaQueryWrapper<KbMember>()
                .eq(KbMember::getKbId, kbId)
                .eq(KbMember::getUserId, userId)
                .eq(KbMember::getRole, ROLE_KB_ADMIN)) > 0;
    }

    private boolean isOrgMember(Long orgId, Long userId) {
        return orgMemberMapper.selectCount(new LambdaQueryWrapper<OrgMember>()
                .eq(OrgMember::getOrgId, orgId)
                .eq(OrgMember::getUserId, userId)) > 0;
    }
}
