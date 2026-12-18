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

package com.zhixing.user.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.ClientException;
import com.zhixing.user.controller.request.ChangePasswordRequest;
import com.zhixing.user.controller.request.UserCreateRequest;
import com.zhixing.user.controller.request.UserPageRequest;
import com.zhixing.user.controller.request.UserUpdateRequest;
import com.zhixing.user.controller.vo.CurrentUserVO;
import com.zhixing.user.controller.vo.UserVO;
import com.zhixing.user.dao.entity.UserDO;
import com.zhixing.user.dao.mapper.UserMapper;
import com.zhixing.user.enums.UserRole;
import com.zhixing.user.service.UserService;

import cn.hutool.crypto.digest.BCrypt;
import lombok.RequiredArgsConstructor;

/**
 * 用户管理服务实现。内置管理员（判定字段 username == "admin"，非按 ID）全操作拒绝，
 * 校验前置、零部分写入；密码全链路 BCrypt 哈希。
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final String BUILTIN_ADMIN_MESSAGE = "内置管理员账号，禁止该操作";

    private final UserMapper userMapper;

    @Override
    public IPage<UserVO> page(UserPageRequest request) {
        LambdaQueryWrapper<UserDO> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(request.getKeyword())) {
            wrapper.and(w -> w.like(UserDO::getUsername, request.getKeyword())
                    .or()
                    .like(UserDO::getRole, request.getKeyword()));
        }
        Page<UserDO> result = userMapper.selectPage(
                new Page<>(request.getCurrent(), request.getSize()), wrapper);
        List<UserVO> records = result.getRecords().stream().map(this::toVO).toList();
        return new Page<UserVO>(result.getCurrent(), result.getSize(), result.getTotal())
                .setRecords(records);
    }

    @Override
    public String create(UserCreateRequest request) {
        requireUsernameFree(request.getUsername());
        UserDO user = UserDO.builder()
                .username(request.getUsername())
                .password(BCrypt.hashpw(request.getPassword(), BCrypt.gensalt()))
                .role(request.getRole())
                .avatar(request.getAvatar())
                .build();
        userMapper.insert(user);
        return user.getId();
    }

    @Override
    public void update(String id, UserUpdateRequest request) {
        UserDO user = requireUser(id);
        protectBuiltinAdmin(user);
        UserDO update = new UserDO();
        update.setId(id);
        if (request.getUsername() != null && !request.getUsername().equals(user.getUsername())) {
            requireUsernameFree(request.getUsername());
            update.setUsername(request.getUsername());
        }
        if (request.getPassword() != null) {
            update.setPassword(BCrypt.hashpw(request.getPassword(), BCrypt.gensalt()));
        }
        update.setRole(request.getRole());
        update.setAvatar(request.getAvatar());
        userMapper.updateById(update);
    }

    @Override
    public void delete(String id) {
        UserDO user = requireUser(id);
        protectBuiltinAdmin(user);
        userMapper.deleteById(id);
    }

    @Override
    public void changePassword(ChangePasswordRequest request) {
        String userId = UserContext.requireUser().getUserId();
        UserDO user = requireUser(userId);
        if (!BCrypt.checkpw(request.getCurrentPassword(), user.getPassword())) {
            throw new ClientException("当前密码错误");
        }
        UserDO update = new UserDO();
        update.setId(userId);
        update.setPassword(BCrypt.hashpw(request.getNewPassword(), BCrypt.gensalt()));
        userMapper.updateById(update);
    }

    @Override
    public CurrentUserVO currentUser() {
        LoginUser user = UserContext.requireUser();
        return CurrentUserVO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .role(user.getRole())
                .avatar(user.getAvatar())
                .build();
    }

    private UserDO requireUser(String id) {
        UserDO user = userMapper.selectById(id);
        if (user == null) {
            throw new ClientException("用户不存在");
        }
        return user;
    }

    private void requireUsernameFree(String username) {
        Long count = userMapper.selectCount(
                Wrappers.<UserDO>lambdaQuery().eq(UserDO::getUsername, username));
        if (count != null && count > 0) {
            throw new ClientException(BaseErrorCode.USER_NAME_EXIST_ERROR);
        }
    }

    private void protectBuiltinAdmin(UserDO user) {
        if (UserRole.ADMIN.getCode().equals(user.getUsername())) {
            throw new ClientException(BUILTIN_ADMIN_MESSAGE);
        }
    }

    private UserVO toVO(UserDO user) {
        return UserVO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .role(user.getRole())
                .avatar(user.getAvatar())
                .createTime(user.getCreateTime())
                .updateTime(user.getUpdateTime())
                .build();
    }
}
