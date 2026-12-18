# 本地仓

一个不依赖账号和云端的 Android 本地内容仓库：统一收放笔记、文件、图片、视频、音频和文档，支持统一搜索、标签、提醒、回收站、备份与急救日志。

- 包名：`com.localhub.app`
- 最低系统：Android 8.0（API 26）
- 当前版本：1.0.2
- 技术栈：Kotlin、Jetpack Compose、SQLite（FTS5，可降级 LIKE）

## 已经可用的部分

- 笔记/备忘录：新建、编辑、自动保存、标签、收藏、历史版本（最多 50 份）。
- 资料库：从系统选择器导入文件；图片网格与全屏查看；视频/音频应用内播放；文档入库。
- 统一搜索：标题、正文、标签、文件名；中文按字检索；FTS5 不可用时自动退回 LIKE，并显示已索引/全库数量。
- 隐私空间：4–12 位本机 PIN 解锁；可把条目移入应用私有 vault；隐私条目不出现在普通列表、搜索、标签、时间线、提醒和状态统计中，也不进入备份。
- 标签与时间线：标签汇总、按标签直接筛选、按创建时间浏览。
- 提醒：给任意条目设置时间，使用系统通知与闹钟；开机后恢复未来提醒。
- 回收站：软删除、恢复、彻底删除、清空。
- 分享入口：接收其它应用分享的文本、图片、视频、音频、PDF/文件；也可注册为图片/视频/音频/PDF/文本的可选打开方式。
- 全界面外观：
  - 深色、浅色、纯黑（AMOLED）三套主题；
  - 主色调、强调色自定义；
  - 自定义背景图，复制到应用私有目录，全局生效；
  - 背景透明度 0%–100%、模糊 0–25px，实时预览；
  - 背景加载失败自动降级纯色，并加自动遮罩保证文字可读。
- 存储：默认应用外部私有目录；可选公共 `LocalHub` 目录（需要系统“所有文件访问”授权，失败自动回私有目录）。
- 备份：数据库快照 + 文件打包为标准 ZIP，通过系统选择器保存到任意位置；备份快照会剔除隐私条目并对快照执行 VACUUM。
- 状态与日志：条目/索引/存储状态、能力清单、分级滚动日志、崩溃日志。
- 急救：独立 `:rescue` 进程的原生界面，可看/复制/清空日志、切换安全模式，不依赖 Compose 主界面。

## 能力边界

应用内“设置 → 能力与状态”是实际状态的唯一清单，状态分为 `READY`（已实现）、`PARTIAL`（部分实现）、`SLOT`（只留接口）、`OFF`（本版明确不做）。

当前需要明确知道的边界：

- 隐私空间是 PIN 隐藏、数据库过滤与私有目录隔离，不是文件加密；能直接读取应用私有目录的人仍可拿到文件。没有指纹解锁或加密容器。
- 批注、RAW、OCR/扫码、本地视觉模型、向量语义搜索、WebDAV、系统日历、应用内备份还原等尚未完整实现；部分只预留了接口。
- 文本型 PDF 会抽取正文进搜索索引（最多前 300 页、文件不超过 80MB、正文最多保留 40 万字符）；扫描版 PDF 没有文字层，仍需 OCR。
- Office/EPUB/纯文本会尽量抽取正文；复杂排版不保证还原。
- 备份目前以导出为主，应用内还原尚未完成；备份包内含 `hub.db`、`manifest.txt` 和 `files/`；隐私条目与隐私文件被排除。
- 页面级 Compose 渲染异常仍会终止当前进程，但会先写崩溃日志并开启安全模式标记；独立急救入口不受主进程影响。数据层、导入、索引、权限和存储失败均已做降级与日志隔离。
- 没有在真实手机上做自动化 UI 测试；本项目已验证 Debug/Release 编译通过。首次安装后建议先新建一条笔记、导入一张图片、设置一次背景和提醒，确认系统权限与通知正常。

## 构建

环境：JDK 17、Android SDK Platform 34、Build Tools 34.0.0、Gradle 8.7。

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
```

Debug APK：`app/build/outputs/apk/debug/app-debug.apk`

Release 构建使用调试签名，仅用于侧载测试：

```bash
./gradlew assembleRelease
```

Release APK：`app/build/outputs/apk/release/app-release.apk`

`local.properties` 不提交，需按本机 SDK 路径自行创建：

```properties
sdk.dir=/path/to/android-sdk
```

## 安装与首次使用

1. 把 APK 传到手机并允许对应文件管理器“安装未知应用”。
2. 安装后打开“本地仓”；桌面还会出现“本地仓急救”入口。
3. 按需授权：通知（提醒）、麦克风（录音）、照片/视频/音频读取（选择媒体）、所有文件访问（仅公共目录模式需要）。
4. 设置页可选择背景图、主题与透明度；资料页可导入文件；首页可新建笔记或录音。
5. 如果主界面异常，打开“本地仓急救”查看/复制日志，或开启安全模式后重启主应用。

## 代码结构

```text
app/src/main/java/com/localhub/app/
  HubApp.kt                 应用启动与各子系统独立初始化
  MainActivity.kt           主导航、分享/打开意图、通知跳转
  RescueActivity.kt         独立进程急救界面
  core/
    AppLog.kt               滚动日志、崩溃日志
    Privacy.kt              PIN、隐私会话与私有 vault 文件移动
    CrashGuard.kt           未捕获异常落盘与安全模式标记
    Settings.kt             主题/背景/存储设置
    Extensions.kt           AI、向量、抽取器、导出目标等扩展接口
    ModuleCatalog.kt        模块注册与独立初始化
    Capabilities.kt         应用内能力状态清单
    Reminder.kt             提醒闹钟、通知、开机恢复
  data/
    Db.kt                   SQLite 表结构与 FTS5
    Repository.kt           唯一数据入口，读写失败隔离
    StorageManager.kt       私有/公共目录、导入、哈希、空间检查
    SearchEngine.kt         FTS5 查询与 LIKE 降级
    Extractors.kt           Office/EPUB/文本正文抽取
    PdfTextExtractor.kt     文本型 PDF 正文抽取
    BackupManager.kt        ZIP 备份导出
  ui/                       Compose 页面、主题、背景、通用组件（含 PrivacyScreen）
```

## 后续扩展方式

- 新功能实现 `FeatureModule` 并在 `ModuleCatalog` 注册；单个模块初始化失败不会阻塞启动。
- 新正文格式实现 `TextExtractor` 并注册到 `ExtensionRegistry`。
- 本地/联网模型实现 `AiEngine`，语义检索实现 `VectorIndex`；未安装时相关入口保持槽位状态。
- 新导出通道实现 `ExportTarget`。
- 数据读写统一走 `Repository`，不要在页面里直接开数据库；新增失败路径要写 `AppLog` 并返回安全结果。
- 新能力落地后同步更新 `Capabilities.kt`，不要把未实现项标成 READY。

## 数据与隐私

- 应用不需要账号，不上传内容；网络权限仅用于系统 WebView/未来可选能力，当前核心流程离线可用。
- 默认文件在应用私有目录；开启公共目录模式后，文件位于 `/storage/emulated/0/LocalHub`。
- 卸载应用会删除私有目录数据；需要保留时先在设置页导出备份。
- 隐私空间用 PIN 隐藏入口，数据行标记为私有，文件移动到 `files/private_vault`；普通列表、搜索和备份会排除隐私内容。
- 这不是加密：PIN 不派生文件密钥，应用私有目录中的文件没有加密保护；忘记 PIN 无法找回，也没有指纹解锁。
- 隐私条目不会进入备份；旧日志中可能仍有导入时记录的文件名，日志不会自动脱敏。

## 仓库

源码：https://github.com/d28452581-cpu/0002
