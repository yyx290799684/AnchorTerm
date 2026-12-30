<div align="center">
  <img src="public/assets/aistudio/AnchorTerm-Lemon-Play_aaba839c.png" alt="AnchorTerm Logo" width="96" height="96" />
  <h1>AnchorTerm</h1>
  <p>面向网络工程师与运维人员的现代 Android 终端与文件传输客户端</p>
  <p>
    <img src="https://img.shields.io/badge/Version-0.2-blue" alt="Version 0.2" />
    <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--37)-green" alt="Android API 24-37" />
    <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF" alt="Kotlin" />
    <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-4285F4" alt="Jetpack Compose" />
    <a href="https://github.com/yyx290799684/AnchorTerm/releases">
     <img src="https://github.com/yyx290799684/AnchorTerm/actions/workflows/buildapk.yml/badge.svg" alt="Build and Release Android APK"/>
    </a>
  </p>
</div>

**AnchorTerm** 是一款基于 Kotlin 和 Jetpack Compose 构建的 Android 多协议终端客户端，支持 **SSH、Telnet、SFTP、FTP、FTPS**，内置 **Android Keystore 加密保险库**、**生物识别/PIN 应用锁**、**VT100 / xterm-256color 多标签终端**、**SecureCRT 风格 Logon Actions 与宏管理**、**SSH 端口转发（-L / -R / -D）**、**SecureCRT `.ini` 关键字高亮**、**加密会话日志** 以及 **局域网 Web 管理控制台**。

---

## 核心功能

### 1. 多协议连接与终端仿真
- **协议支持**：SSH、Telnet（终端）以及 SFTP、FTP、FTPS（文件传输）。
- **多标签终端**：支持同时维持多个活跃会话，切换标签自动显示未读输出指示点；关闭活跃/连接中标签弹出确认框，已断开标签直接关闭。
- **VT100 / xterm-256color 仿真**：支持自动换行切换、双指捏合缩放字号（6sp–24sp）、文本选择复制、长文本截图分享、终端缓冲搜索以及全屏沉浸模式。
- **双排扩展键栏**：可自定义快捷按键与短语方案，支持分组级/会话级绑定，并区分服务器与路由器（VRP 等）对端类型。
- **密码缺失/错误重试**：密码认证模式未预填密码或认证失败时，连接过程会弹窗提示输入新密码并重新登录。

### 2. 会话、分组与布局管理
- **竖屏/横屏自适应**：竖屏自动切换为**列表模式**，横屏自动切换为**平铺卡片模式**（当前方向下仍支持手动临时切换）。
- **视图状态保持**：从终端或其他页面返回会话列表时，保持原有的滚动位置、分组筛选和搜索关键词。
- **统一元数据展示**：列表模式与平铺模式均在名称后显示协议标签，并在第三行统一展示分组、关联凭据、端口转发数量（`-L/-R/-D`）与 Logon Actions 规则数量。
- **高效编辑与整理**：支持收藏置顶、拖拽排序、多选批量操作（删除、可滚动分组移动弹窗、绑定/解绑凭据、批量设置快捷方案）；点击“复制”会打开预填原配置与密码的编辑窗口，名称自动追加 `(Copy)` 后缀。
- **智能重复提示**：仅当**会话名 + IP/主机 + 端口 + 用户名**四项完全一致（忽略大小写）时弹出重复确认提示，确认后仍可继续添加。
- **导入 / 导出**：支持 JSON 导入导出，默认去除明文密码，也支持口令加密导出敏感凭据。

### 3. Logon Actions 与宏管理（App + Web 双端）
- **Expect / Send 自动化**：会话连接后，按顺序匹配终端输出（支持普通文本或正则表达式，自动剥离 ANSI 转义序列）并自动发送指令。
- **统一宏占位符**：指令内容支持直接输入字符串，也支持引用宏占位符（如 `{PWD}`，忽略大小写）。多个会话可复用同一宏，只需在宏管理中统一维护。
- **日志脱敏保护**：标记为机密的宏值使用系统 Keystore 加密保存，并自动在会话日志中遮蔽脱敏；Web 接口读取状态时绝不返回机密宏明文。

### 4. SSH 端口转发
- 支持三种标准 SSH 转发模式：
  - **本地转发**（`ssh -L`）
  - **远程转发**（`ssh -R`）
  - **动态 SOCKS5 转发**（`ssh -D`）
- 可在会话编辑时预配置，也可在活跃终端会话中实时查看状态与增删规则。

### 5. 关键字高亮与加密会话日志
- **SecureCRT `.ini` 高亮兼容**：内置 `colorful-network` 配色方案，支持导入、编辑与保存 SecureCRT `Keyword List V3` `.ini` 文件，自动适配深浅背景。
- **自动/手动加密记录**：支持设置全局“自动开启会话日志”，原始终端输出以加密形式保存（不额外添加每行时间戳），自动对敏感密码与机密宏脱敏。
- **内置日志查看器**：支持列表搜索、内容高亮搜索与“仅匹配行”过滤、**自动换行/不换行切换**、**应用关键字高亮方案**、**双指捏合缩放字号**、复制、导出明文与系统分享。

### 6. 文件传输（SFTP / FTP / FTPS）
- 基于 Android **SAF（Storage Access Framework）** 选择本地文件/目录，无需申请宽泛存储权限。
- 支持上传、下载、传输队列管理以及冲突策略配置。

### 7. 局域网 Web 管理控制台
- 在手机端开启后，可在电脑浏览器访问管理会话、分组、快捷方案、宏管理、Logon Actions、关键字高亮方案以及会话日志，并支持批量粘贴/文件导入。
- 使用 6 位动态访问 PIN 鉴权，支持一键刷新 PIN。
- **后台与锁屏保活**：Web 控制台运行期间自动保持前台服务活跃并持有 CPU `WakeLock` 与 Wi-Fi 锁，避免锁屏或切后台导致页面失联；关闭后自动释放锁。

### 8. 实时通知（Android 16+ Live Update 兼容）
- 支持 Android 16+ 升级型实时通知（Promoted Ongoing Notification），兼容 Android 7.0–15 常规常驻通知。
- 精简显示设备名（单台直显设备名，多台显示数量及状态列表），提供一键“全部断开”。
- **断开临时提示**：有设备断开时，实时通知会临时更新显示“已断开 XXX”，**3 秒后自动恢复**——若仍有活跃设备则显示剩余设备，否则自动消除通知（无传输与 Web 管理时）。

---

## 安全设计

- **Android Keystore 加密保险库**：会话密码、关联凭据、SSH 私钥、机密宏值以及会话日志均通过系统 Keystore 派生密钥加密存储。
- **应用锁**：支持生物识别（指纹/人脸）、系统锁屏凭据及自定义 PIN 解锁，可选择“仅首次启动验证”或“每次从后台返回均验证”，支持防截屏（`FLAG_SECURE`）与剪贴板敏感内容自动清除。
- **SSH 主机密钥校验**：首次连接确认指纹，密钥变化时强告警阻断，防范中间人攻击。
- **明文协议风险提示**：连接 Telnet / FTP 等明文协议前提示安全风险。
- **最小权限原则**：不申请 `READ_EXTERNAL_STORAGE` / `READ_MEDIA_*` 等宽泛存储权限，所有本地文件导出与导入均通过 SAF 完成。

---

## 技术栈与主要依赖

| 类别 | 技术 / 库 |
| --- | --- |
| 语言与构建 | Kotlin `2.4.21`、AGP `9.1.1`、Gradle Kotlin DSL、KSP `2.3.14` |
| UI 框架 | Jetpack Compose（BOM `2026.06.01`）、Material 3、Edge-to-Edge、中英双语（`en` / `zh`） |
| 数据持久化 | Room `2.7.0`（SQLite）、DataStore Preferences `1.1.7` |
| 协议与加密 | JSch (`com.github.mwiede:jsch:0.2.21`)、Apache Commons Net `3.11.1`、Bouncy Castle `1.78.1` |
| 安全认证 | AndroidX Biometric `1.1.0`、Android Keystore |
| 测试 | JUnit 4、Robolectric `4.16.1`、Compose UI Test、Kotlinx Coroutines Test |

---

## 项目结构

```text
app/src/main/java/com/yangyx/AnchorTerm/
├── data/          # Room 数据库、DAO、Entity、Repository、DataStore 偏好与高亮方案存储
├── model/         # 会话、分组、凭据、快捷方案、宏、Logon Actions、端口转发等数据模型
├── protocol/      # SSH / Telnet / SFTP / FTP 适配器、SOCKS5 代理、Expect/Send 执行器、对端识别
├── security/      # Keystore 加解密、SecretVault、生物识别锁、SSH 密钥管理、日志加密与脱敏、导出导入
├── server/        # 局域网嵌入式 Web 控制台服务与前端页面（LanWebConsoleServer / Html）
├── service/       # 前台服务、Android 16+ 实时通知、WakeLock / WifiLock 保活
├── terminal/      # VT100/xterm 终端仿真、Canvas 渲染、按键编码、SecureCRT 高亮、截图渲染
└── ui/
    ├── screens/   # 会话、终端、文件、密钥、设置主界面
    ├── components/# 编辑弹窗、宏管理、Logon Actions、端口转发、日志查看器、安全弹窗等
    └── theme/     # Material 3 主题、配色与字体
```

---

## 本地构建与测试

### 环境要求
- JDK 17+
- Android SDK（`minSdk = 24`，`compileSdk = 37`，`targetSdk = 37`）

### 常用命令

```bash
# 编译 Debug APK
./gradlew assembleDebug

# 运行本地单元测试与 Robolectric 测试
./gradlew :app:testDebugUnitTest

# 编译 Release APK（需提供签名环境变量）
STORE_PASSWORD=*** KEY_ALIAS=*** KEY_PASSWORD=*** ./gradlew assembleRelease
```

---

## GitHub Actions 自动打包与发布

仓库已内置 `.github/workflows/buildapk.yml`，在 `main` 分支修改构建或源码文件时（或手动触发 `workflow_dispatch`）会自动编译 Release APK、根据 `app/build.gradle.kts` 中的 `versionName` 提取版本号、生成更新日志并发布到 GitHub Releases。

请在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中配置以下 Secrets：

| Secret 名称 | 说明 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 签名 `.jks` 文件的 Base64 编码字符串 |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore 密码 |
| `ANDROID_KEYSTORE_ALIAS` | 密钥别名（Key Alias） |
| `ANDROID_KEY_PASSWORD` | 密钥密码 |

---

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | SSH / Telnet / SFTP / FTP 连接及网络切换检测 |
| `USE_BIOMETRIC` | 生物识别与系统锁屏凭据解锁应用 |
| `POST_NOTIFICATIONS` / `POST_PROMOTED_NOTIFICATIONS` | 显示连接状态、断开告警及 Android 16+ 实时通知 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | 维持后台终端会话、文件传输与局域网 Web 控制台运行 |
| `WAKE_LOCK` | 开启 Web 控制台时防止手机锁屏休眠导致连接中断 |

---

## 说明

- 包名：`com.yangyx.AnchorTerm`
- 当前版本：`v0.2`（`versionCode = 2`）
- 界面支持简体中文与英文，可在应用设置中切换。
