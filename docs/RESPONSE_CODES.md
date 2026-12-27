# EVA 业务响应码速查

自 EVA 1.2.1.9 起生效。上线前先让客户端兼容新旧业务码，再升级服务端。响应体结构、HTTP 状态、权限字典值和审计操作类型不变。

## 定位方法

面向用户的提示说明操作结果和可采取的下一步。内部类名、数据库结构和异常原因留在服务端，通过响应码定位。例如 `0x00101-00007` 表示检测到时钟回拨，`0x00101-00006` 表示节点编号超出范围。

在本页搜索完整编码，点所在分组的枚举链接定位源文件。例如 `0x00200-00005` 表示认证模块、登录与会话分组、登录失效。宿主可用 `auth.login_expired` 覆盖提示。

- 编码固定 13 个字符，形式为 `0x0MMGG-NNNNN`。各段均为十进制数字字符串，保留前导零。开头的 `0` 标识脚手架，`MM` 对应模块，`GG` 对应业务分组，`NNNNN` 为组内序号。
- 只在分组内追加未用序号。禁止按枚举位置生成、删除后复用或随包重命名而调整已发布编号。新增模块先登记编号。
- 以 `success` 判断请求结果，按完整 `code` 处理具体业务分支。旧版部分成功响应统一返回 `0000`，旧码也有跨业务重号，迁移时结合请求入口和枚举名称识别。下表“旧定义”列为原枚举值。
- 消息先按 `业务域.枚举名小写` 查找，再查当前响应码，最后用默认文案。宿主使用旧数字键覆盖过文案的，升级时改为相应业务键。`NULL_MSG` 保留空消息。

| 模块号 | 归属 |
| --- | --- |
| 01 | eva-core 通用业务与文件工具 |
| 02 | eva-auth-core 认证、授权、注册与开放接口 |
| 03 | eva-sys 系统管理 |
| 04 | eva-cache 缓存与流水号 |
| 05 | eva-file 上传及存储 |
| 06 | eva-license 许可 |

## 0x00100 成功 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00100-00001` | 0000 | `common.operate_success` | 操作成功 |
| `0x00100-00002` | 0000 | `common.save_success` | 保存成功 |
| `0x00100-00003` | 0000 | `common.edit_success` | 编辑成功 |
| `0x00100-00004` | 0000 | `common.delete_success` | 删除成功 |
| `0x00100-00005` | 0000 | `common.query_success` | 查询成功 |

## 0x00101 系统 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00101-00001` | 0x000-00000 | `common.server_error` | 操作失败，请稍后重试。若问题持续，请联系管理员 |
| `0x00101-00002` | 0x000-00001 | `common.server_error_convert` | 无法处理这条信息，请联系管理员 |
| `0x00101-00003` | 0x000-00003 | `common.server_error_enum_unknown_code` | 所选内容无效，请重新选择 |
| `0x00101-00004` | 0x000-00004 | `common.server_error_enum_notinit` | 暂时无法加载选项，请联系管理员 |
| `0x00101-00005` | 0x000-00005 | `common.server_error_enum_404` | 之前保存的选项已不可用，请联系管理员 |
| `0x00101-00006` | 0x000-00015 | `common.server_error_idget_lrem` | 系统设置有误，无法完成操作，请联系管理员 |
| `0x00101-00007` | 0x000-00016 | `common.server_error_idget_isc` | 操作暂时无法完成，请稍后重试 |

## 0x00102 记录 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00102-00001` | 0x000-02001 | `common.can_not_find_record` | 无法找到指定记录 [{0}] |
| `0x00102-00002` | 0x000-02002 | `common.child_exist` | [{0}] 下还有其他记录，无法删除 |
| `0x00102-00003` | 0x000-02 | `common.parent_not_available` | 请先启用上级，再启用当前项 |
| `0x00102-00004` | 0x001 | `common.null_id` | 请选择要操作的记录 |
| `0x00102-00005` | 0x002 | `common.null_param_id` | 请选择要操作的记录 [{0}] |

## 0x00103 操作 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00103-00001` | 0100 | — | 空消息 |
| `0x00103-00002` | 0106 | `common.operate_failed` | 操作失败 |

## 0x00104 参数 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00104-00001` | 0x0400-00001 | `common.param_lost` | 提交的信息不完整，请检查后再试 |
| `0x00104-00002` | 0x0400-00002 | `common.param_error` | 提交的信息有误，请检查后再试 |
| `0x00104-00003` | 0x0400-00003 | `common.duplicate_code_error` | 编码重复，请使用其他编码 |
| `0x00104-00004` | 4008 | `common.param_type_error` | 填写的内容格式不正确，请检查后再试 |
| `0x00104-00005` | 4009 | `common.param_length` | 填写的内容长度不符合要求，请检查后再试 |

## 0x00105 请求 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00105-00001` | 4011 | `common.request_method_error` | 当前操作不受支持，请刷新页面后再试 |
| `0x00105-00002` | 4012 | `common.request_too_more` | 操作过于频繁，请稍后再试 |
| `0x00105-00003` | 4015 | `common.request_media_error` | 无法识别提交的内容，请检查格式后再试 |

## 0x00106 访问 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00106-00001` | 4200 | `common.permission_deny` | 你没有权限执行此操作 |
| `0x00106-00002` | 4201 | `common.black_ip_deny` | IP 地址 [{0}] 已被禁止访问 |
| `0x00106-00003` | 4202 | `common.mid_deny` | 无法访问此功能，请联系管理员 |

## 0x00107 历史 · [CommonCodes](../eva-core/src/main/java/org/pkaq/eva/core/codes/CommonCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00107-00001` | 4319 | `common.can_not_insert_history` | 无法保存变更记录，请联系管理员 |
| `0x00107-00002` | 4320 | `common.history_log_can_not_null` | 变更记录功能尚未设置，请联系管理员 |

## 0x00108 文件工具 · [FileToolCodes](../eva-core/src/main/java/org/pkaq/eva/core/util/file/FileToolCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00108-00001` | 0x0500-00004 | `file.filedel_error` | 文件删除失败 |
| `0x00108-00002` | 0x0500-00005 | `file.file_srcordestnull_error` | 源文件或目标文件缺失 |
| `0x00108-00003` | 0x0500-00008 | `file.file_cannot_readpic` | 无法读取图片数据，可能不是有效的图像格式 |

## 0x00200 登录与会话 · [AuthCodes](../eva-auth/eva-auth-core/src/main/java/org/pkaq/eva/auth/AuthCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00200-00001` | 0x000-00000 | `auth.login_failed` | 登录失败 |
| `0x00200-00002` | 0x000-00001 | `auth.account_or_pwd_error` | 用户名或密码错误 |
| `0x00200-00003` | 0x000-00003 | `auth.account_locked` | 账号已锁定 |
| `0x00200-00004` | 0x000-00004 | `auth.login_error` | 登录失败，请检查登录信息后重试 |
| `0x00200-00005` | 0x000-00005 | `auth.login_expired` | 未登录或登录已失效，请重新登录 |
| `0x00200-00006` | 0x000-00006 | `auth.permission_expired` | 用户权限不足，请联系管理员 |
| `0x00200-00007` | 0x000-00007 | `auth.login_fail_count_locked` | 登录失败次数过多，请在 {0} 分钟后重试 |
| `0x00200-00008` | 0x000-00008 | `auth.login_captcha_fail` | 验证码校验失败，请重试 |
| `0x00200-00009` | 0x000-00011 | `auth.login_replaced` | 账号已在别处登录，当前登录已失效 |
| `0x00200-00010` | 0x000-00012 | `auth.login_tenant_auth_expired` | 当前授权已失效 |
| `0x00200-00011` | 0x000-00023 | `auth.perm_ver_changed` | 权限已变更，请重新登录 |
| `0x00200-00012` | 0x000-00024 | `auth.resource_forbidden` | 无权访问该资源 |
| `0x00200-00013` | 新增 | `auth.session_unavailable` | 暂时无法确认登录状态，请稍后重试 |

## 0x00201 开放接口 · [AuthCodes](../eva-auth/eva-auth-core/src/main/java/org/pkaq/eva/auth/AuthCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00201-00001` | 0x000-00013 | `auth.openapi_invalid_timestamp_format` | 无效的时间戳格式 |
| `0x00201-00002` | 0x000-00014 | `auth.openapi_app_key_not_found` | AppKey未找到 |
| `0x00201-00003` | 0x000-00015 | `auth.openapi_invalid_or_expired_app_key` | 无效或过期的AppKey |
| `0x00201-00004` | 0x000-00016 | `auth.openapi_invalid_signature` | 无效的签名 |
| `0x00201-00005` | 0x000-00017 | `auth.openapi_no_permission` | 无权限访问此API |
| `0x00201-00006` | 0x000-00018 | `auth.openapi_authentication_failed` | 认证失败 |
| `0x00201-00007` | 0x000-00019 | `auth.openapi_unexpected_auth_error` | 认证异常错误 |
| `0x00201-00008` | 0x000-00020 | `auth.openapi_timestamp_out_of_tolerance` | 时间戳超出容忍范围 |
| `0x00201-00009` | 0x000-00021 | `auth.openapi_signature_generation_failed` | 生成签名失败 |
| `0x00201-00010` | 0x000-00022 | `auth.openapi_request_error` | 请求资源无法访问 |

## 0x00202 注册 · [AuthCodes](../eva-auth/eva-auth-core/src/main/java/org/pkaq/eva/auth/AuthCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00202-00001` | 0x000-00025 | `auth.registration_disabled` | 自助注册未开启 |
| `0x00202-00002` | 0x000-00026 | `auth.registration_invalid_account` | 账号长度为 3 至 64 个字符，首位须为英文字母或数字，其余可用英文字母、数字、下划线、英文句点或连字符 |
| `0x00202-00003` | 0x000-00027 | `auth.registration_invalid_password` | 密码至少 8 个字符，最多 72 个 UTF-8 字节，不能全为空白或包含控制字符 |
| `0x00202-00004` | 0x000-00028 | `auth.registration_duplicate_account` | 账号已存在 |
| `0x00202-00005` | 0x000-00029 | `auth.registration_invalid_nickname` | 昵称最多 64 个字符，且不能包含控制字符 |

## 0x00203 认证结果 · [AuthCodes](../eva-auth/eva-auth-core/src/main/java/org/pkaq/eva/auth/AuthCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00203-00001` | 0001 | `auth.login_success` | 登录成功，欢迎回来 |
| `0x00203-00002` | 0003 | `auth.login_success_welcome` | 登录成功，欢迎回来 [{0}] |
| `0x00203-00003` | 0005 | `auth.loginout_success` | 已退出登录 |
| `0x00203-00004` | 0014 | `auth.login_warning_continue` | 该用户已登录 |
| `0x00203-00005` | 4000 | `auth.token_not_verify` | 无法确认登录身份，请重新登录 |

## 0x00300 账号 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00300-00001` | 0x001-01000 | `sys.account_already_exist` | 用户账号已存在 |
| `0x00300-00002` | 0x001-01001 | `sys.bad_org_password` | 密码为空或不正确，请检查后重试 |
| `0x00300-00003` | 0x001-01002 | `sys.cannot_find_user` | 权限不足或无法查询到该用户 |
| `0x00300-00004` | 0x001-01006 | `sys.account_or_code_already_exist` | 用户账号或编码已存在 |
| `0x00300-00005` | 0x001-01007 | `sys.user_account_limit` | 暂时无法新增用户，请联系管理员检查可用账号数量 |
| `0x00300-00006` | 0x001-01008 | `sys.user_account_illegal` | 非法的用户名 |
| `0x00300-00007` | 0x0001-0701-0008 | `sys.email_already_exist` | 邮箱已存在 |
| `0x00300-00008` | 0x0001-0701-0009 | `sys.tel_already_exist` | 手机号已存在 |
| `0x00300-00009` | 0x0001-0701-0010 | `sys.job_number_already_exist` | 工号已存在 |

## 0x00301 租户 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00301-00001` | 0x000-02000 | `sys.tenant_code_already_exist` | 租户编码已被占用，请更换编码 |
| `0x00301-00002` | 0x001-02010 | `sys.tenant_code_invalid` | 租户编码须以小写字母开头，包含1至6位小写字母、数字或下划线 |
| `0x00301-00003` | 0x001-02011 | `sys.tenant_code_immutable` | 租户编码创建后不可更改 |
| `0x00301-00004` | 0x001-02012 | `sys.tenant_schema_occupied` | 无法完成该租户的设置，请联系管理员 |
| `0x00301-00005` | 0x000-02001 | `sys.tenant_name_already_exist` | 租户名称已存在 |
| `0x00301-00006` | 0x000-02001 | `sys.tenant_code_or_name_already_exist` | 租户编码或名称已存在 |
| `0x00301-00007` | 0x0001-0701-0011 | `sys.tenant_coed_name_exist` | 请使用其他租户编码或名称 |

## 0x00302 资源 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00302-00001` | 0x000-03001 | `sys.module_resource_used` | 模块下存在已经被引用的资源，无法删除 |
| `0x00302-00002` | 0x0001-0701-0010 | `sys.module_resource_coed_exist` | 资源编码已存在 |
| `0x00302-00003` | 4301 | `sys.path_already_exist` | 模块路径已经存在 |
| `0x00302-00004` | 4305 | `sys.resource_used` | 资源已经被引用，无法删除 |

## 0x00303 字典 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00303-00001` | 0x0000-10001 | `sys.dict_code_exists` | 字典或字典项编码重复，请使用其他编码 |
| `0x00303-00002` | 0x0000-10002 | `sys.dict_snapshot_invalid` | 无法加载选项列表，请联系管理员 |
| `0x00303-00003` | 4314 | `sys.dict_code_exist` | 字典编码已存在 |

## 0x00304 通用管理 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00304-00001` | 0x001-01003 | `sys.checkfield_already_exist` | 请填写用户账号或用户编码 |
| `0x00304-00002` | 0x001-01005 | `sys.code_already_exist` | 用户编码已存在 |
| `0x00304-00003` | 0x001-01009 | `sys.read_only_record` | 系统内置数据不可编辑 |
| `0x00304-00004` | 0x0001-00001 | `sys.file_type_error` | 文件上传格式有误，请选择支持的格式 |
| `0x00304-00005` | 0x0001-0701-0001 | `sys.miss_code_or_name` | 请填写编码或名称 |
| `0x00304-00006` | 0x0001-0701-0002 | `sys.duplicate_code_or_name` | 同一上级下已存在相同的岗位编码或名称 |
| `0x00304-00007` | 0x0001-0701-0003 | `sys.delete_limit` | 超过最大限制,最多仅允许同时删除100条记录 |
| `0x00304-00008` | 0x0001-0701-0004 | `sys.record_not_found` | 记录未找到或已删除 |
| `0x00304-00009` | 0x0001-0701-0006 | `sys.unable_to_delete` | 该部门下已存在多个用户，无法删除 |
| `0x00304-00010` | 0x0001-0701-0005 | `sys.delete_existence_child_node` | 所选记录中有下级内容，无法删除 |
| `0x00304-00011` | 0x0001-0701-0011 | `sys.ware_file_not_type` | 文件类型不存在 |
| `0x00304-00012` | 0x0001-0701-0012 | `sys.ware_import_download_error` | 导出数据有误 |
| `0x00304-00013` | 0x0001-0701-0014 | `sys.ware_import_is_empty_error` | 导入数据为空 |
| `0x00304-00014` | 4303 | `sys.code_exist` | 编码 [{0}] 已存在 |

## 0x00305 用户导入 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00305-00001` | 0x0001-0701-0015 | `sys.user_import_duplicate_code_or_name` | [{0}] 用户账号、工号或手机号已存在 |
| `0x00305-00002` | 0x0001-0701-0016 | `sys.user_import_code_or_name_not_emity` | [{0}] 请填写用户账号、工号和手机号 |
| `0x00305-00003` | 0x0001-0701-0017 | `sys.user_import_name_not_emity` | [{0}] 请填写用户姓名 |
| `0x00305-00004` | 0x0001-0701-0018 | `sys.user_import_account_not_emity` | [{0}] 请填写用户账号 |
| `0x00305-00005` | 0x0001-0701-0019 | `sys.user_import_job_number_not_emity` | [{0}] 请填写工号 |
| `0x00305-00006` | 0x0001-0701-0020 | `sys.user_import_post_not_emity` | [{0}] 请填写岗位编码 |
| `0x00305-00007` | 0x0001-0701-0021 | `sys.user_import_dept_not_emity` | [{0}] 请填写部门编码 |
| `0x00305-00008` | 0x0001-0701-0022 | `sys.user_import_tel_not_emity` | [{0}] 请填写手机号 |
| `0x00305-00009` | 0x0001-0701-0023 | `sys.user_import_post_not_find` | [{0}] 用户的岗位编码不存在，请核对岗位信息 |
| `0x00305-00010` | 0x0001-0701-0024 | `sys.user_import_dept_not_find` | [{0}] 用户的部门编码不存在，请核对部门信息 |

## 0x00306 岗位导入 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00306-00001` | 0x0001-0702-0001 | `sys.post_import_title_not_find` | [{0}] 找不到对应的岗位名称 |
| `0x00306-00002` | 0x0001-0702-0002 | `sys.post_import_code_not_find` | [{0}] 岗位编码不存在 |
| `0x00306-00003` | 0x0001-0702-0003 | `sys.post_import_leve_not_find` | [{0}] 找不到对应的岗位职级 |
| `0x00306-00004` | 0x0001-0702-0004 | `sys.post_import_duplicate_code` | [{0}] 岗位编码已存在 |

## 0x00307 部门导入 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00307-00001` | 0x0001-0703-0001 | `sys.dept_import_title_not_find` | [{0}] 找不到对应的部门名称 |
| `0x00307-00002` | 0x0001-0703-0002 | `sys.dept_import_code_not_find` | [{0}] 部门编码不存在 |
| `0x00307-00003` | 0x0001-0703-0003 | `sys.dept_import_duplicate_code` | [{0}] 部门编码已存在 |

## 0x00308 角色 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00308-00001` | 4304 | `sys.role_code_exist` | 权限编码已经存在 |

## 0x00309 组织 · [SysCodes](../eva-modules/eva-sys/src/main/java/org/pkaq/eva/sys/SysCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00309-00001` | 4310 | `sys.org_code_exist` | 同一上级下已存在相同的组织编码或名称 |
| `0x00309-00002` | 4313 | `sys.org_type_invalid` | 不能在 [{0}] 下添加 [{1}] |
| `0x00309-00003` | 4315 | `sys.org_type_no_exist` | 找不到组织类型 [{0}]，请联系管理员 |
| `0x00309-00004` | 4316 | `sys.no_change_org` | 不能修改所属组织 |

## 0x00400 缓存 · [CacheCodes](../eva-components/eva-starter-cache/src/main/java/org/pkaq/eva/cache/CacheCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00400-00001` | 0x000-07000 | `cache.server_error_cache_period` | 流水号重置周期无效，请设为按日、按月或按年重置 |

## 0x00500 上传 · [UploadCodes](../eva-components/eva-starter-file/src/main/java/org/pkaq/eva/file/UploadCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00500-00001` | 0x0500-00001 | `upload.fileio_error` | 文件读取时发生错误 |
| `0x00500-00002` | 0x0500-00002 | `upload.filename_error` | 文件名称错误 |
| `0x00500-00003` | 0x0500-00003 | `upload.filesave_error` | 文件保存失败 |
| `0x00500-00004` | 0x0500-00006 | `upload.filetype_not_supported` | 不支持的文件格式 |
| `0x00500-00005` | 0x0500-00007 | `upload.file_size_exceeds_limit` | 文件大小超出限制 |

## 0x00600 许可 · [LicenseCodes](../eva-components/eva-starter-license/src/main/java/org/pkaq/eva/license/LicenseCodes.java)

| 业务响应码 | 旧定义 | 国际化键 | 默认文案 |
| --- | --- | --- | --- |
| `0x00600-00001` | 0010 | `license.license_installed` | License 安装成功 |
| `0x00600-00002` | 0011 | `license.license_verified` | License 验证成功 |
| `0x00600-00003` | 0012 | `license.license_refresh` | License 更新成功 |
| `0x00600-00004` | 0013 | `license.license_ipmac_verified` | IP、MAC地址验证通过 |
| `0x00600-00005` | 4210 | `license.license_badip` | IP 地址验证不通过 |
| `0x00600-00006` | 4211 | `license.license_badmac` | MAC 地址验证不通过 |
| `0x00600-00007` | 4213 | `license.license_licensehasexpired` | 证书已经过期 |
| `0x00600-00008` | 4214 | `license.license_licenseverifyfailed` | 证书验证失败 |
