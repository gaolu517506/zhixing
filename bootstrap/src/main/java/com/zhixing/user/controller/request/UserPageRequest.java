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

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.user.dao.entity.UserDO;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 分页查询用户请求（GET /users）：继承 Page 承载 current/size，keyword 对用户名/角色模糊过滤（可空）。
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class UserPageRequest extends Page<UserDO> {

    private static final long serialVersionUID = 1L;

    /**
     * 关键字（用户名/角色模糊，可空）。
     */
    private String keyword;
}
