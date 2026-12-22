# Spotify 英文 E 标

LSPosed 模块，包名 `io.github.dsavdai.spotifyexplicitbadgee`。仅在 `com.spotify.music` 中加载，目标是将中文「儿童不宜」角标显示为浅灰方形 E。模块不改动 Spotify 安装包、播放设置或内容过滤规则。

## 构建和安装

1. 将本目录作为仓库根目录推送到 GitHub 的 main 或 master 分支，或在 Actions 中手动运行 Build APK。
2. 在成功的工作流中下载 `SpotifyExplicitBadgeE-debug`，解压并安装 APK。模块没有启动器页面。
3. 在 LSPosed 中启用「Spotify 英文 E 标」，确认作用域勾选 Spotify，强行停止并重新打开 Spotify。停用后重启 Spotify 即可恢复。

本地构建需要 JDK 17、Gradle 8.9、Android SDK Platform 35 和 Android 构建工具。配置 ANDROID_HOME 或 local.properties 中的 sdk.dir，然后在项目根目录运行 `gradle :app:assembleDebug`。输出位于 `app/build/outputs/apk/debug/app-debug.apk`。与参考工程一致，使用外部 Gradle，无 Wrapper。Xposed API 82 仅在编译时引用。

## 匹配与绘制

- Resources 只处理 Spotify 包内名称含 explicit 且去除首尾空白后为「儿童不宜」的短资源。保留返回字符串的对象身份，避免将所有单字 E 当作角标。
- 独立 TextView 匹配完整短标签，用带键的 Tag 保存样式，测量时限定为 15 或 16 dp 正方形，圆角 2 dp。换成普通内容时恢复样式并解除尺寸限制。可选的 AppCompat setTextFuture 入口让控件在测量时自行消费异步结果，模块不等待 Future。
- 行内 ReplacementSpan 依据覆盖文字、图片来源、资源 ID 或无障碍信息判断，复制原文本并仅替换命中的绘制区间。纯文字前缀需要空白分隔，且有独立样式范围或歌手字段标识。不会全文搜索替换。
- ImageView 按当前描述或 explicit 控件 ID 判断，测量并在绘制时使用方形 Drawable，不覆盖原图片。保留传入的无障碍描述。日志可用 `adb logcat -s SpotifyExplicitE` 查看。
- 不依赖 Spotify 混淆类名。纯 Compose、自绘画布、无可识别信息的占位 Span 或图片可能无法匹配。恰好与标签同名的独立短文本仍可能误命中。父布局裁剪也可能限制实际显示尺寸。

## 真机检查清单

- 在列表、歌单、搜索、专辑页查看 clean slate 和 Feeling Whitney，确认 E 与歌手名对齐。
- 播放 clean slate，确认播放页 E 接近英文版，未被压扁。切换到普通歌曲并快速滚动列表，检查背景、字体和宽高是否恢复。
- 检查包含「儿童不宜」的普通长句、歌词、评论和单字歌名 E。切换英文界面检查原版标记。
