# QQ 邮箱验证码接口迁移计划（Java + OkHttp3）

## Context

用户希望将 `C:\Users\28620\Desktop\reverse\kkj` 中的邮箱发送接口迁移到当前 Android 工程，使用 Java 和 OkHttp3，保持实现简单且不新增界面。

源码实际调用第三方站点 `POST /api/app/send-code` 发送邮箱验证码，并非 QQ 邮箱官方发信 API。核心包括 `KkjApi.java` 的请求构造和 `KkjSigner.java` 的请求签名。原 `main` 含 10000 次循环及真实邮箱样本，这部分不迁移。Android 端只保留单次、显式、授权测试调用，不加入跑批、自动重试或启动时自动请求。

## 推荐实施方案

### 1. 保持单模块，补充依赖与权限

修改：

- `gradle/libs.versions.toml`：增加 OkHttp3 3.14.9 及同版本 MockWebServer 测试依赖，避免引入 Kotlin 运行库。
- `app/build.gradle`：增加 `implementation libs.okhttp` 和 `testImplementation libs.mockwebserver`，保持 Java 11 与现有插件不变。
- `app/src/main/AndroidManifest.xml`：仅增加 `android.permission.INTERNET`，不开放明文流量，不改变现有启动 Activity。

不修改 `settings.gradle`、根 `build.gradle`、`MainActivity.java` 和现有架构文档；本次不一次性创建规划中的五个模块。

### 2. 移植签名算法

新增：

- `app/src/main/java/me/jing/smssend/mail/kkj/KkjSigner.java`

从 `C:\Users\28620\Desktop\reverse\kkj\KkjSigner.java` 移植设备 ID、key 派生、参数排序、Body Hash 和 HMAC-SHA256 签名逻辑，删除 `main`、视频示例和无关代码。

兼容性处理：

- `Instant.now().getEpochSecond()` 改为 `System.currentTimeMillis() / 1000L`。
- `List.of`、`String.join` 改为 `ArrayList` 和 `StringBuilder`，避免额外 desugaring 配置。
- 使用明确的 `GeneralSecurityException`，由客户端转换为 `IOException`。
- 保持签名使用最终发送的同一份 UTF-8 紧凑 JSON，时间戳使用秒，第二次 HMAC 的 key 使用第一次结果的小写十六进制字符串字节。

### 3. 使用 OkHttp3 封装单次邮箱验证码请求

新增：

- `app/src/main/java/me/jing/smssend/mail/kkj/KkjEmailCodeClient.java`

设计为一个轻量客户端：

- 构造时注入 `baseUrl` 和 `deviceId`，不写死生产服务地址；测试传入 MockWebServer 地址。
- 提供 `newSendCodeCall(String email, int type, String token)`，仅构造一个一次性 OkHttp `Call`，由调用方显式 `execute()` 或 `enqueue()`。
- 请求路径固定为 `/api/app/send-code`，请求体保持 `email`、`type` 字段顺序，类型仅接受源码支持的 `1`、`2`。
- Token 由调用方运行时传入；非空时添加 `Authorization: Bearer <token>`，不写入代码、资源、日志或 `BuildConfig`。
- 复制签名所需请求头、JSON Content-Type 和 User-Agent；不记录邮箱、Token、签名头或原始响应。
- 配置 10 秒连接超时、60 秒读写/调用超时，关闭自动重定向和连接失败重试，避免一次显式操作产生隐式重复请求。
- 校验空邮箱、控制字符和非法类型；保证 JSON 控制字符正确转义。
- 不迁移视频 API、循环、收件人列表、真实邮箱、Token 刷新、批量调度或自动重试。

Android 调用约束写入类注释：主线程只能使用 `enqueue()`；`execute()` 必须在工作线程执行。响应必须由调用方关闭，未来更新 UI 时需自行切回主线程。本期不增加 Executor、Service、WorkManager 或 UI。

### 4. 增加完全离线的测试

新增：

- `app/src/test/java/me/jing/smssend/mail/kkj/KkjSignerTest.java`
- `app/src/test/java/me/jing/smssend/mail/kkj/KkjEmailCodeClientTest.java`

测试内容：

- 使用固定虚拟参数验证签名黄金样例、query 排序、null 忽略和 Body Hash。
- 使用 MockWebServer 验证 POST 路径、精确 JSON、Content-Type、全部签名头和可选 Bearer Token。
- 根据录制请求中的 timestamp/nonce 重算并校验签名。
- 验证非法邮箱或类型在联网前失败。
- 对 401、429、500 模拟响应验证只收到一次请求，不发生自动刷新或重试。
- 测试数据统一使用 `user@example.invalid`、虚拟 deviceId 和 `test-token`，不访问真实第三方服务。

## 关键源文件复核结论

- `KkjApi.java` 的 `sendCode` 原始实现没有添加 Authorization；迁移后仅在调用方明确提供 Token 时注入，不错误添加 `site_jwt` Cookie。
- `site_jwt` 是原浏览器 localStorage 键，不是需要迁移的 Cookie。
- 签名路径不包含域名、末尾斜杠或查询串；`Authorization`、Content-Type 和 User-Agent 不参与签名。
- 原 JSON 转义只处理引号和反斜杠，迁移时需要补齐控制字符防护。
- 本次无需迁移或分析视频业务接口。

## Verification

在 `D:\AndroidSeething\Source\SMS` 执行：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

如 Wrapper 再次因下载超时失败，使用本机已缓存的 Gradle 9.3.1 可执行文件运行同一组任务。

验收标准：

1. 单元测试全部通过，测试过程没有真实网络请求。
2. `assembleDebug` 和 `lintDebug` 成功，无 Java API 兼容性错误。
3. 合并 Manifest 包含 INTERNET 权限且保留 MAIN/LAUNCHER Activity。
4. APK 正常生成，启动页面不变且不会自动发送请求。
5. 源码中不存在真实邮箱、真实 Token、循环发送或批量收件人实现。
