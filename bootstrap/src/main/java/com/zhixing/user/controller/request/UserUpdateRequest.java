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

package com.zhixing.user.controller.request;

import lombok.Data;

/**
 * 更新用户请求体（PUT /users/{id}，字段均可选更新）。
 */
@Data
public class UserUpdateRequest {

    /**
     * 用户名（可选更新）。
     */
    private String username;

    /**
     * 密码（可选更新，入库前 BCrypt 哈希）。
     */
    private String password;

    /**
     * 角色（可选更新）。
     */
    private String role;

    /**
     * 头像（可选更新）。
     */
    private String avatar;
}
