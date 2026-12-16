# SpotifyCarBridge

`v1.2.1` / `versionCode 10201`

面向 OPPO Car+ 与 Spotify 的 LSPosed 媒体浏览与同步歌词互操作桥接模块。模块在已安装的 Car+ 与 Spotify 进程内做结构适配，让车机把 Spotify 当作认证媒体应用，并显示车机媒体布局与同步歌词。

## 核心能力

- 认证媒体列表注入与结构适配，不篡改应用签名。
- 动态选取已启用且已导出的 Spotify `MediaBrowserService` 作为服务路由。
- 基于调用方包名，并用 `PackageManager.getPackagesForUid` 核对 UID 实际拥有的包，对 `onGetRoot` 所在信任路径做局部兼容放行。
- Car+ 车机四菜单双参数兼容，同时支持 13 参与 14 参 `HomeConfig`。
- Car+ 歌词 UI 白名单跨版本结构解锁，适配普通与沉浸式 `LrcView`。
- 主动同步歌词拉取：仅使用 LRCLIB 公开接口；进程内最多缓存 32 首，时间戳规范为 3 位毫秒；已有的原生被动捕获优先保留。搜索结果必须对上曲名和歌手，并拒绝伴奏、翻唱、Live、Remix 等版本不一致的候选。版本标签只比较曲名，不因歌手名里带有 Live、Cover、Acoustic 而误拒。连续切歌会放弃尚未返回的旧请求。`/api/get` 的同步歌词时长容差与搜索一致，约 8 秒。
- Spotify 进程稳定性守卫：只拒绝 `com.android.systemui` 在 media3 API23 媒体浏览路径上的连接，避免主线程空等。`onGetRoot` 沿媒体服务父类查找，不依赖某一层恰好声明该方法。会话尚未就绪时，对 `UninitializedPropertyAccessException` 做有限次同线程重试；新的播放指令会取消还没执行的旧重试。回调钩子整组安装，失败则回滚。Car+ 不在拒绝范围内。
- 结构识别结果按 APK 指纹缓存在目标应用的私有 cache 目录，加快进程重启后的钩子安装。同一份缓存的读、改、写使用同一把锁，避免并发更新丢掉字段。缓存不含歌词或账号。
- 车机迷你控制胶囊左移、循环 / 随机切换，以及原生收藏状态桥接。

## 产品边界与明确不做（Non-Goals & Boundaries）

### 作用域限制

LSPosed 作用域仅限 `com.oplus.ocar` 与 `com.spotify.music`。模块本身声明零 Android 权限，不修改原版 APK，不重签、不替换系统或应用签名，也不影响日常手机端 Spotify 使用。在 LSPosed 中禁用或卸载本模块后，两个应用回到各自原有行为。

### 明确不做

- 不用于破解或绕过 Spotify Premium、DRM、广告或账号限制。
- 不解密音频流。
- 不调用 Spotify 私有 HTTP 接口，不读取账号凭据或 Token。
- 不伪装、不盗用其他音乐应用的包名、AppID 或 Secret。
- 不采集、不落盘、不上报任何用户隐私、听歌记录或设备硬件标识。
- 不承诺适配非 OPPO Car+ 车机系统，也不保证永久兼容上游应用未来的破坏性更新。

### 外网请求透明声明

仅当车机连接播放并发生切歌，且进程内歌词缓存未命中时，后台才向公开歌词接口 `https://lrclib.net` 发送曲目名、歌手、专辑与时长参数。请求不含用户 ID、账号 Token 或设备信息。拉到的歌词只放在进程内存缓存中（最多 32 首，15 分钟过期），不写入磁盘。

## 兼容环境

- Android 10 及以上（API 29+，`minSdk 29`，`targetSdk 35`）
- LSPosed（`libxposed API 100+`；模块元数据声明 `minApiVersion=100`）
- 已在真机确认的范围：v1.0.0 的媒体浏览与同步歌词（OPPO Car+ `17.32.x` / `17.33.1` / `17.33.2`，Spotify `9.2.x`）；v1.2.1 所含修复（PR #3 + PR #5）已于 2026-12-16 在 OnePlus PLK110 / Android 17 / Car+ `17.33.2_0cdc398_202612021214` / Spotify `9.2.10.3028` 上车验收（守卫拦截、冷启动 DEX 缓存命中、主动 LRCLIB 连续 3 首推送，详见 Issue #4）。繁简折叠回退路径与 Spotify 被动在线抓词未在该次验收中覆盖。

其他车机系统、其他 Spotify 渠道包，以及上述范围之外的版本，不在本仓库的兼容承诺内。

## 安装与使用

1. 安装与当前版本匹配的 LSPosed，并保持 Zygisk 或你所用的 LSPosed 运行方式已生效。
2. 安装本模块 APK。
3. 在 LSPosed 中启用 SpotifyCarBridge，作用域只勾选 `com.oplus.ocar` 与 `com.spotify.music`。不要把作用域扩到其他应用。
4. 强制停止或重启 Car+ 与 Spotify 进程，必要时重启设备，使作用域生效。
5. 连接车机后从 Car+ 打开 Spotify。手机上单独打开 Spotify 时，不应依赖本模块。

模块不申请 Android 权限。若 LSPosed 作用域未包含上述两个包，桥接不会工作。

## 自行构建

需要 JDK 17 与 Android SDK（`compileSdk 35`，Build-Tools `34.0.0`）。POSIX 环境使用仓库自带的 `gradlew`：

```sh
./gradlew :module:testReleaseUnitTest :module:testDebugUnitTest :module:assembleRelease --no-daemon
```

未提供签名配置时，`assembleRelease` 产出未签名包。需要签名时：

1. 复制 `keystore.properties.example` 为 `keystore.properties`（该文件已被 `.gitignore` 忽略）。
2. 在副本中填写 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。`storeFile` 可写绝对路径；相对路径相对 `keystore.properties` 所在目录解析，而不是相对 `module/`。
3. 构建时传入：

```sh
./gradlew :module:assembleRelease --no-daemon -Pkeystore.config=keystore.properties
```

不要把 `keystore.properties`、`*.jks` 或 `*.keystore` 提交进仓库。可选环境变量 `SCB_BUILD_ROOT` 指向仓库外的目录时，Gradle 会把构建输出写到该目录，而不是写进源码树。

## 卸载与回滚

在 LSPosed 中禁用 SpotifyCarBridge，或直接卸载模块 APK，然后重启 Car+ 与 Spotify 进程（或重启设备）。这会完整恢复原有行为。不需要清除 Spotify 或 Car+ 的应用数据，模块也不在应用私有目录保存歌词或账号数据。

## 免责声明

本项目仅供个人设备上的互操作与学习研究。使用者自行承担安装、作用域配置和上游版本变化带来的风险。Spotify、OPPO、Car+、LSPosed 及相关名称与商标归各自权利人所有。本仓库与这些权利人没有关联，也不表示获得其认可或授权。

许可证见 [LICENSE](LICENSE)。安全与隐私边界见 [SECURITY.md](SECURITY.md)。
