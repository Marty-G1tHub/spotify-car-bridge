# 安全与隐私

## 边界

SpotifyCarBridge 是一个作用域受限的 LSPosed 模块，只声明作用于 `com.oplus.ocar` 与 `com.spotify.music`。安装包不申请任何 Android 权限，不替换、不重签 Spotify 或 Car+，也不把自己注册成另一个音乐应用。

模块不做下列事情：

- 不绕过 Spotify Premium、DRM、广告或账号限制。
- 不解密、不导出音频流。
- 不请求 Spotify 私有 HTTP API，不读取账号、Cookie、OAuth Token 或密码。
- 不使用其他应用的包名、AppID 或客户端密钥。
- 不采集、不落盘、不上报用户身份、听歌历史或硬件标识。

## 最小权限与 UID 校验

信任放行是失败关闭的。调用方包名必须是 `com.oplus.ocar`。模块再用 `PackageManager.getPackagesForUid` 检查该 UID 是否真的拥有这个包，避免只凭一个可伪造的包名字符串放行。核对失败或系统接口抛错时保持原逻辑，不放宽信任。

`onGetRoot` 路径只用于已通过上述校验的 Car+ 媒体浏览连接，并保留诊断日志。它不向其他 UID 开放 Spotify 的媒体根节点。

歌词与收藏桥接同样要求真实的 Car+ 调用方。对不上包名或 UID 时直接拒绝，不猜测、不降级成“任何媒体浏览器都可用”。

## 公开歌词请求

主动歌词只在车机正在播放、曲目变化，且进程内缓存没有这首歌时发生。客户端请求 `https://lrclib.net` 的公开查询接口，参数是曲目名、歌手、专辑和时长。User-Agent 仅为 `SpotifyCarBridge/` 加模块版本号。

请求里没有账号、用户 ID、设备序列号或广告标识。响应歌词进入进程内 `LyricsMemoryCache`：最多 32 条，超过 15 分钟的条目会被丢弃。歌词不写文件、不进数据库、不同步到云端。原生 Spotify 已经捕获到的歌词优先保留，主动结果不会覆盖它。

v1.1.0 起，选用搜索结果前会核对返回的曲名、歌手、是否伴奏，以及翻唱 / Live / Remix 等版本标签。核对失败就放弃这次主动歌词。请求字段没有增加。

v1.2.0 起，版本标签只比较曲名，避免歌手名本身含有 Live、Cover 或 Acoustic 时被误拒。`/api/get` 的同步歌词时长容差与搜索一致，约 8 秒。连续切歌时，尚未返回的旧请求不再写入缓存。这些改动不增加请求字段。

结构识别坐标会写入目标应用私有 cache 目录中的 `scb-hook-cache-v1.properties`。内容只有 APK 路径、大小、修改时间、模块 versionCode，以及已解析的类名和方法名。不含歌词、账号或硬件标识。APK 或模块版本对不上就整份丢弃，安装钩子前仍校验反射签名。

稳定性守卫只拒绝包名为 `com.android.systemui` 的 media3 API23 媒体浏览连接，并只吞掉会话未初始化时的 `UninitializedPropertyAccessException`。这是收窄故障路径，不向其他 UID 开放 Spotify 媒体根节点。

进程内诊断文字可能出现在 logcat 或 LSPosed 日志中，用于判断钩子是否装上。这些文字不包含账号凭据。面包屑文件只记录模块加载与钩子状态的短标记，用于对抗车机进程日志被系统配额丢弃的情况，不记录曲目清单或用户身份。

## 构建与密钥

仓库不包含签名密钥。`keystore.properties`、`*.jks`、`*.keystore` 与 `secrets/` 均被忽略。发布构建只有在显式传入 `-Pkeystore.config` 且属性文件中存在 `storeFile` 时才签名，否则产出未签名包。CI 不提供密钥，也不上传签名包。

## 漏洞反馈

请使用本仓库 GitHub Security Advisories 私下报告安全问题（仓库主页 → Security → Report a vulnerability）。在补丁发布前，不要在公开 Issue 中粘贴可复现的利用细节、账号数据或仍有效的绕过步骤。

报告时请写明模块版本（当前为 `1.2.0` / `10200`）、LSPosed 版本、Car+ 与 Spotify 的版本号，以及问题属于权限扩大、数据外传、签名篡改还是崩溃。本项目不设赏金。
