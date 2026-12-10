# 测压系统当前架构说明

## 1. 文档目的

本文档记录当前 Android 工程的**实际代码结构**，并约定后续短信、QQ 邮件接口和跑批能力的扩展方式。

当前阶段以简单、可直接调用为原则，不提前拆分过多 Gradle 模块，不引入复杂框架，也不依赖 WebView 或 JavaScript 引擎执行接口逻辑。

系统包含两个业务方向：

- QQ 邮件接口：已接入 KKJ、Apifox 邮箱验证码接口。
- 短信接口：尚未开始接入，后续按相同边界扩展。

当前接口能力用于自有或已获得明确授权的测试目标。现有 QQ 邮件入口只提供单次显式调用，不包含循环发送或批量执行。

## 2. 当前技术基线

| 项目 | 当前配置 |
| --- | --- |
| Android 模块 | 仅 `:app` |
| 开发语言 | Java |
| Java 版本 | Java 11 |
| 包名 / namespace | `me.jing.smssend` |
| applicationId | `me.jing.smssend` |
| minSdk | 24 |
| targetSdk | 36 |
| HTTP 客户端 | OkHttp3 3.14.9 |
| 单元测试 | JUnit 4.13.2 |
| 网络测试 | MockWebServer 3.14.9 |
| 依赖管理 | Gradle Version Catalog |
| 网络权限 | `android.permission.INTERNET` |

依赖版本集中维护在 `gradle/libs.versions.toml`，模块依赖声明位于 `app/build.gradle`。

## 3. 当前实际目录结构

```text
SMS/
├── app/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/me/jing/smssend/
│       │   │   ├── MainActivity.java
│       │   │   └── qqmail/
│       │   │       ├── kkj/
│       │   │       │   ├── QQ_kkj.java
│       │   │       │   ├── KkjEmailCodeClient.java
│       │   │       │   └── KkjSigner.java
│       │   │       └── apifox/
│       │   │           ├── QQ_apifox.java
│       │   │           └── ApifoxEmailCaptchaClient.java
│       │   └── res/
│       │
│       └── test/java/me/jing/smssend/
│           ├── ExampleUnitTest.java
│           └── qqmail/
│               ├── kkj/
│               │   ├── QQ_kkjTest.java
│               │   ├── KkjEmailCodeClientTest.java
│               │   └── KkjSignerTest.java
│               └── apifox/
│                   ├── QQ_apifoxTest.java
│                   └── ApifoxEmailCaptchaClientTest.java
│
├── gradle/
│   └── libs.versions.toml
├── md/
│   └── ARCHITECTURE.md
├── build.gradle
└── settings.gradle
```

`settings.gradle` 当前只包含：

```text
:app
```

之前的五模块方案仅作为扩展参考，不代表当前工程已经创建 `core`、`batch`、`channel-sms` 或 `channel-qqmail` 模块。

## 4. 当前分层方式

当前采用“单模块、业务包分层、接口门面简化调用”的结构。

```text
业务调用方
    │
    ▼
QQ_kkj.send(email)
    │
    ▼
KkjEmailCodeClient
    ├── 参数校验
    ├── 请求地址和 JSON 构造
    ├── Token 请求头处理
    ├── OkHttp Call 创建
    │
    ▼
KkjSigner
    ├── 设备 ID 派生密钥
    ├── Body Hash
    ├── 请求参数排序
    └── HMAC-SHA256 签名
    │
    ▼
OkHttp3 异步执行
```

### 4.1 MainActivity

`MainActivity` 当前只负责：

- 提供应用的 MAIN/LAUNCHER 启动入口。
- 显示基础应用名称。
- 不承担接口协议、签名或跑批逻辑。

当前没有自动发送请求。后续增加界面时，Activity 只能调用业务入口，不应直接构造 KKJ 请求或签名。

### 4.2 QQ_kkj

`QQ_kkj` 是面向业务调用方的静态门面，当前调用方式为：

```java
import me.jing.smssend.qqmail.kkj.QQ_kkj;

QQ_kkj.send("测试邮箱");
```

当前封装的默认行为：

- 服务地址固定为 KKJ 服务地址。
- 固定发送注册验证码，即 `type = 1`。
- Token 默认为 `null`。
- 设备 ID 在进程首次加载时生成，并在当前进程内复用。
- 使用 OkHttp `enqueue()` 异步执行，不阻塞 Android 主线程。
- 返回 OkHttp `Call`，调用方可以忽略，也可以保存后调用 `cancel()`。
- 自动关闭响应。
- 请求失败通过 Logcat 输出，标签为 `qqmail_kkj`。
- 当前不向上层返回业务响应内容。

门面只负责提供简单默认值，不承载签名算法和通用请求细节。

### 4.3 KkjEmailCodeClient

`KkjEmailCodeClient` 是可独立测试的接口客户端，负责：

- 接收调用方注入的 `baseUrl` 和 `deviceId`。
- 校验邮箱格式、控制字符和验证码类型。
- 构造 `/api/app/send-code` 的紧凑 JSON 请求体。
- 调用 `KkjSigner` 生成签名请求头。
- 根据可选 Token 添加 `Authorization: Bearer <token>`。
- 创建一次性 OkHttp `Call`。

当前网络策略：

- 连接超时 10 秒。
- 读取、写入和调用超时 60 秒。
- 关闭连接失败自动重试。
- 关闭 HTTP 与 HTTPS 自动重定向。
- 不包含自动重试、Token 刷新或批量调度。

该类的同步 `execute()` 只能在工作线程调用；Android 主线程使用 `enqueue()`。同步调用的 Response 必须由调用方关闭。

### 4.4 KkjSigner

`KkjSigner` 只负责签名，不负责网络请求。

主要职责：

- 生成 `web-<uuid>` 格式的设备 ID。
- 派生接口签名密钥。
- 对查询参数按 key 排序并忽略 null 值。
- 对最终发送的 UTF-8 请求体计算 SHA-256 Body Hash。
- 生成 HMAC-SHA256 签名及相关 `X-*` 请求头。

签名必须使用最终发送的同一份 JSON 文本，时间戳使用秒，第二次 HMAC 使用第一次结果的小写十六进制字符串字节作为 key。

## 5. 当前包边界

### 5.1 qqmail 包

`me.jing.smssend.qqmail` 是 QQ 邮件业务总包。

每个独立服务或站点继续使用二级包隔离，例如：

```text
qqmail/
├── kkj/
│   ├── QQ_kkj.java
│   ├── KkjEmailCodeClient.java
│   └── KkjSigner.java
└── apifox/
    ├── QQ_apifox.java
    └── ApifoxEmailCaptchaClient.java
```

一个服务的门面、客户端、签名和测试放在同一业务包内，避免不同站点的模型和签名算法相互混用。

### 5.2 短信业务预留

后续短信接口建议放在：

```text
me.jing.smssend.sms/
└── provider_name/
    ├── SmsProviderFacade.java
    ├── ProviderClient.java
    └── ProviderSigner.java
```

具体类名可根据接口特点调整，不强制所有接口都具有 Signer 或独立门面。

### 5.3 公共代码抽取原则

当前不提前建立庞大的 `core` 模块。只有出现至少两个真实复用场景后，再抽取公共能力，例如：

- 多个接口共用统一的执行结果模型。
- 多个接口共用网络超时和客户端配置。
- 多个接口共用任务记录或数据库。
- 多个接口共用跑批限速、取消和重试策略。

抽取顺序优先为“先公共包，后公共模块”，避免一次性重构整个工程。

## 6. 测试结构

测试包与生产包保持一致。

### 6.1 KkjSignerTest

覆盖：

- 原接口签名黄金样例。
- POST 请求 Body Hash 和签名。
- 查询参数排序。
- null 参数忽略。
- 设备 ID 格式。

### 6.2 KkjEmailCodeClientTest

使用 MockWebServer 完全离线验证：

- POST 方法和请求路径。
- 精确 JSON 请求体。
- Content-Type 和签名请求头。
- Bearer Token 的添加与省略。
- 非法参数在联网前失败。
- 401、429、500 响应不发生自动重试。

测试使用虚拟邮箱、虚拟设备 ID 和测试 Token，不访问真实服务。

### 6.3 QQ_kkjTest

当前覆盖一行调用入口的非法邮箱参数校验，确保无效输入不会进入网络执行阶段。

后续如果扩展门面行为，应通过可替换客户端或测试配置验证请求次数和默认参数，不能在单元测试中直接请求真实 KKJ 服务。

## 7. 当前尚未包含的能力

以下内容目前没有实现，不应在调用时假设已经存在：

- 短信发送接口。
- 通用跑批任务模型。
- 批量收件人管理。
- 循环或定时发送。
- 全局限速和任务总量控制。
- WorkManager 调度。
- Room 数据库。
- 接口运行历史与报告。
- KKJ 登录、Token 获取和 Token 刷新。
- 设备 ID 跨进程持久化。
- 面向 UI 的成功或失败结果回调。
- 通用 JSON 响应解析。

## 8. 后续新增接口规范

新增一个接口时按以下顺序实施：

1. 判断所属业务包：`qqmail` 或 `sms`。
2. 以服务或站点名称建立独立二级包。
3. 将签名、请求构造、响应解析和网络执行按实际复杂度拆分。
4. 如果调用参数较多，再增加类似 `QQ_kkj` 的轻量门面。
5. 门面提供常用默认值，底层客户端保留可测试性和必要配置能力。
6. 使用 MockWebServer 和本地响应样本添加离线测试。
7. 不在 Activity 中写签名、请求拼接或批量任务逻辑。
8. 不在应用启动时自动执行真实接口请求。

## 9. 跑批能力的演进方式

当确实开始组合多个接口执行跑批时，再新增独立的 `batch` 包：

```text
me.jing.smssend.batch/
├── model/       # 任务、步骤、执行策略、运行结果
├── planner/     # 任务展开与步骤编排
├── executor/    # 有界执行、速率限制、取消
├── recovery/    # 有限重试、失败分类、恢复
└── report/      # 结果汇总与报告
```

基本原则：

- 跑批引擎通过统一抽象调用接口，不直接判断 KKJ 或其他站点类型。
- 具体接口不自行实现全局并发、重试和数据库逻辑。
- 所有任务必须具备明确的速率、总量、超时和停止边界。
- 重试必须有限，不能对明确的失败或限制响应盲目重试。

只有当包依赖明显变复杂、需要独立复用或独立测试时，才进一步将 `batch` 或公共能力拆成 Gradle 模块。

## 10. 安全与敏感信息约束

- 仅调用自有或明确授权的测试目标。
- 不在源码、测试和资源中保存真实邮箱、Token、Cookie 或密码。
- 不将 Token 编译进 APK 或写入普通日志。
- 响应原始内容记录前必须脱敏。
- 不通过批量循环规避服务端限制。
- 不新增绕过验证码、鉴权、访问控制或第三方风控的能力。
- 后续跑批必须具备硬性的速率上限、任务总量上限和主动停止机制。

## 11. 构建与验证命令

在项目根目录执行：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

验收要求：

1. 单元测试全部通过，且不访问真实第三方服务。
2. Debug APK 构建成功。
3. Lint 检查通过。
4. Manifest 保留 INTERNET 权限和 MAIN/LAUNCHER Activity。
5. 新增接口没有将真实凭据、真实测试邮箱或批量循环带入测试代码。

## 12. 当前架构结论

当前最适合本项目的结构是：

- 保持单 `:app` 模块。
- 在包级区分 QQ 邮件和短信业务。
- 在每个业务下按服务或站点隔离接口实现。
- 使用门面简化常用调用，使用底层客户端保留配置与测试能力。
- 签名算法与网络执行保持分离。
- 通过离线测试验证签名和请求协议。
- 根据真实业务增长再抽取公共包、跑批引擎或 Gradle 模块。

该结构优先满足当前业务需求，避免为了预设架构而增加不必要的模块和框架。
