package com.zhixing.service;

import com.zhixing.TestAuth;
import com.zhixing.common.auth.AuthChannel;
import com.zhixing.common.auth.AuthContext;
import com.zhixing.common.auth.CurrentUser;
import com.zhixing.dao.mapper.ApiTokenMapper;
import com.zhixing.dao.mapper.AuthSessionMapper;
import com.zhixing.dao.mapper.AuthUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 凭据撤销不变式真库验证：重置密码/禁用账号必须撤销全部 web session 与 ACTIVE API token；
 * 启用账号不复活历史凭据。旧 session/token 在处置后必须保持失效。
 */
@SpringBootTest
class CredentialRevocationIntegrationTest {

    @Autowired
    private AdminUserService adminUserService;
    @Autowired
    private AuthService authService;
    @Autowired
    private ApiTokenService apiTokenService;
    @Autowired
    private AuthUserMapper authUserMapper;
    @Autowired
    private AuthSessionMapper authSessionMapper;
    @Autowired
    private ApiTokenMapper apiTokenMapper;

    private TestAuth.SeededUser admin;
    private AdminUserService.UserView target;
    private final List<Long> targetIds = new ArrayList<>();
    private final List<Long> tokenIds = new ArrayList<>();
    private String username;

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        admin = TestAuth.seed(authUserMapper, authSessionMapper, "cred-admin-" + tag, "ADMIN");
        username = "cred-user-" + tag;
        AuthContext.set(new CurrentUser(admin.id(), admin.username(), "ADMIN", AuthChannel.WEB));
        target = adminUserService.create(new AdminUserService.CreateUserRequest(username, "old-pass-123", "USER"));
        targetIds.add(target.id());
    }

    @AfterEach
    void cleanup() {
        for (Long tokenId : tokenIds) {
            apiTokenMapper.deleteById(tokenId);
        }
        tokenIds.clear();
        for (Long userId : targetIds) {
            authSessionMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.zhixing.dao.entity.AuthSession>()
                    .eq(com.zhixing.dao.entity.AuthSession::getUserId, userId));
            authUserMapper.deleteById(userId);
        }
        targetIds.clear();
        TestAuth.cleanup(authUserMapper, authSessionMapper, admin);
        AuthContext.clear();
    }

    private String issueToken() {
        ApiTokenService.IssuedToken issued = apiTokenService.issue("cred-it-" + System.nanoTime(),
                target.id(), 100, null);
        tokenIds.add(issued.id());
        return issued.plaintextToken();
    }

    @Test
    void 重置密码撤销全部webSession与apiToken_新密码可登录() {
        String web1 = authService.login(new AuthService.LoginRequest(username, "old-pass-123")).token();
        String web2 = authService.login(new AuthService.LoginRequest(username, "old-pass-123")).token();
        String apiToken = issueToken();
        assertThat(authService.validate(web1)).isNotNull();
        assertThat(authService.validate(web2)).isNotNull();
        assertThat(apiTokenService.resolve(apiToken)).isNotNull();

        AuthContext.set(new CurrentUser(admin.id(), admin.username(), "ADMIN", AuthChannel.WEB));
        adminUserService.patch(target.id(), new AdminUserService.PatchUserRequest("RESET_PASSWORD", "new-pass-456"));

        assertThat(authService.validate(web1)).isNull();
        assertThat(authService.validate(web2)).isNull();
        assertThat(apiTokenService.resolve(apiToken)).isNull();

        AuthContext.clear();
        assertThat(authService.login(new AuthService.LoginRequest(username, "new-pass-456")).token()).isNotBlank();
    }

    @Test
    void 禁用撤销凭据_启用不复活旧凭据() {
        String webSession = authService.login(new AuthService.LoginRequest(username, "old-pass-123")).token();
        String apiToken = issueToken();
        assertThat(apiTokenService.resolve(apiToken)).isNotNull();

        AuthContext.set(new CurrentUser(admin.id(), admin.username(), "ADMIN", AuthChannel.WEB));
        adminUserService.patch(target.id(), new AdminUserService.PatchUserRequest("DISABLE", null));
        assertThat(authService.validate(webSession)).isNull();
        assertThat(apiTokenService.resolve(apiToken)).isNull();

        // 启用仅恢复账号资格：旧 session 已删、旧 token 已 REVOKED，均不复活
        adminUserService.patch(target.id(), new AdminUserService.PatchUserRequest("ENABLE", null));
        assertThat(authService.validate(webSession)).isNull();
        assertThat(apiTokenService.resolve(apiToken)).isNull();

        // 旧密码在启用后仍可用（密码未重置），但旧 token 保持失效
        AuthContext.clear();
        assertThat(authService.login(new AuthService.LoginRequest(username, "old-pass-123")).token()).isNotBlank();
        assertThat(apiTokenService.resolve(apiToken)).isNull();
    }
}
