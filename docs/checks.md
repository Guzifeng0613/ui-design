# 检验记录

## 已执行

| 范围 | 结果 |
| --- | --- |
| Java 17 源码与 Android 17 API 37 | 15 个源文件完成解析和类型分析，0 条诊断。未生成 Android 类文件 |
| XML、资源和工程 | 核对 Manifest 入口、声明权限、资源引用、29 项平台属性、主题、SDK 版本、Wrapper 和示例文件 |
| JVM 独立逻辑 | 5,085 项断言通过，包括 5,000 组固定随机种子的尺寸边界情况 |
| 原型交互 | Chromium、Firefox、WebKit 无头浏览器通过。解压后仅加载 index.html，无外部资源请求 |
| 交换文件 | 应用的 Exchange 写出 ZIP 后重新读取，规范化 JSON 一致。核对两个条目、文本转义、重复 ID、越界坐标、无效目标、不支持的路径、超大文件与过深嵌套 |

核心测试直接使用应用内不依赖 Android UI 的生产类。覆盖反向拖框、缩放中心、尺寸往返、五种约束、掌宽过滤、笔和触摸优先级、取消单个触点、连续撤销重做、引用清理、弹窗位置和四边滑动。浏览器测试使用真实导出文件，检查跳转和返回、弹窗、四边手势、反向关闭、标注、悬停、窄屏布局和脚本字符转义。Chromium 另用触屏事件检查长按抑制点击和手指边缘滑动。

## 在 Windows 上复检

需要 JDK 17 或更新版本、Android 17 的 `android.jar`、Python 3 和 Playwright。脚本默认查找 `JAVA_HOME`，未设置时使用 Android Studio 自带的 JBR。检查目录 `.check` 已被 Git 忽略。

在 PowerShell 7 的项目根目录执行以下命令。可直接将已安装的 SDK 路径传给 `-AndroidJar`。测试依赖 [android-json](https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/) 只为宿主机里的 JSON 读写提供兼容实现，脚本会检查 SHA-256。

```powershell
New-Item -ItemType Directory -Path .check -Force | Out-Null
Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar' -OutFile .check/android-json.jar
./tools/check.ps1 -AndroidJar "$env:ANDROID_HOME/platforms/android-37/android.jar"
python tools/verify_project.py
python -m pip install playwright
python -m playwright install chromium firefox webkit
python -X utf8 tools/browser_checks.py chromium firefox webkit
```

- `Inspect.java` 只调用 Java 前端的解析和类型分析。没有调用 Gradle、DEX、APK 打包或安装。
- `check.ps1` 用 javac 准备独立的 JVM 测试程序，临时产物位于 `.check/host`。执行后会按当前内置示例重新生成 `examples/` 中的 JSON、HTML、ZIP 和本地转义样例。
- `verify_project.py` 默认检查本地资源和配置。如果存在 `.check/platform.zip`，还会读取其公开资源表。也可传入 SDK 平台压缩包路径。本次使用 [Google Android 17 平台包](https://dl.google.com/android/repository/platform-37.0_r02.zip)，完整性已按 Google 仓库索引核对。
- Chromium 和 Firefox 使用离线上下文。Windows WebKit 在该模式下会拦截本地文件，因此测试对 HTTP 和 HTTPS 显式阻断并断言外部请求为零。

## 真机验收边界

本轮没有编译 Android 应用、运行模拟器或连接平板。源码分析和宿主机逻辑检验无法证明厂商固件、Android 窗口和文档提供程序的实际行为。建议真机验收覆盖以下操作。

1. OPPO Pad 5 Pro 横屏新建手机尺寸画布，Pencil 3 Pro 正向及反向拖框，检查实时预览、落笔与抬笔位置。关闭吸附后核对非整格坐标。
2. 书写中侧掌搭在屏幕与工具栏，抬掌不丢笔。笔身双击一次只切一次工具，笔尾擦除后可撤销。确认悬停冷却结束后双指捏合可用。
3. 拖动过程中切到系统手势或后台，确认没有生成残留框。旋转竖屏后仅显示提示，转回时保留编辑内容。测试分屏、系统栏、输入法遮挡和返回手势。
4. 编辑多个项目并重启，确认最后的合法操作保存。通过设备系统文件选择器导出 ZIP，再导入并核对两个独立项目、页面提示、位置标注和交互目标。
5. 打开内置示例，分别从白色画布的四边内滑。测试按钮显示相同浮层、长按不触发跳转、反向滑动关闭。
