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

package com.zhixing.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.user.controller.request.ChangePasswordRequest;
import com.zhixing.user.controller.request.UserCreateRequest;
import com.zhixing.user.controller.request.UserPageRequest;
import com.zhixing.user.controller.request.UserUpdateRequest;
import com.zhixing.user.controller.vo.CurrentUserVO;
import com.zhixing.user.controller.vo.UserVO;

/**
 * 用户管理服务：分页查询 / 创建 / 更新 / 删除（内置 admin 保护）/ 修改当前密码 / 当前用户。
 */
public interface UserService {

    /**
     * 分页查询用户（keyword 对用户名/角色模糊，可空）。
     */
    IPage<UserVO> page(UserPageRequest request);

    /**
     * 创建用户：用户名唯一校验 + 密码 BCrypt 哈希入库，返回新用户 ID。
     */
    String create(UserCreateRequest request);

    /**
     * 更新用户：目标为内置管理员时拒绝全部更新动作（校验前置，零部分写入）。
     */
    void update(String id, UserUpdateRequest request);

    /**
     * 删除用户（逻辑删除）：目标为内置管理员时拒绝。
     */
    void delete(String id);

    /**
     * 修改当前登录用户密码：校验旧密码后 BCrypt 哈希写入新密码。
     */
    void changePassword(ChangePasswordRequest request);

    /**
     * 当前登录用户（从 UserContext 取）。
     */
    CurrentUserVO currentUser();
}
