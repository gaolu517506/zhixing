/**
 * 用户对话归属 seam：普通入口只签发本人会话与运行能力，ADMIN 运维查询走独立接口。
 * Owned capability 只能由本包实现创建，调用方不能凭裸 ID 伪造归属。
 */
package com.zhixing.core.ownership;
