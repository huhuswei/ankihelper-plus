# AnkiHelper Plus

## 项目简介
AnkiHelper Plus 是基于 [mmjang/ankihelper](https://github.com/mmjang/ankihelper.git) 的分支项目，旨在进一步优化和扩展 Anki 划词助手的功能。本项目保留了原项目的核心功能，并在此基础上进行了改进和增强，以提供更好的用户体验。

## 版本
当前版本：v0.24.0

## 主要功能
### 划词制卡
- **剪切板划词**：支持从剪切板直接划词制卡
- **Chrome 弹出菜单划词**：在 Chrome 浏览器中通过右键菜单划词
- **FBReader 划词**：支持在 FBReader 应用中划词
- **悬浮球取词**：通过悬浮球快速取词，支持任意应用中的文本选取
- **截图查询**：支持通过截图识别文本并进行查询，方便获取单词释义

### 词典支持
- **内置词典**：集成多种词典数据，包括柯林斯、朗文等
- **自定义词典**：支持导入自定义词典数据，满足个性化需求
- **多词典查询**：支持同时查询多个词典，获取更全面的解释

### 方案管理
- **划词方案配置**：提供灵活的划词方案配置，支持不同场景下的划词需求
- **模板自定义**：支持自定义卡片模板，满足不同学习需求
- **字段映射**：支持字段映射配置，灵活控制卡片内容

### 卡片管理
- **标签功能**：支持为卡片添加标签，方便分类和管理
- **回链功能**：支持通过卡片跳转到原文位置，帮助回忆语境
- **批量处理**：支持批量导入、导出和修改卡片

### 其他功能
- **多语言支持**：支持多种语言的学习，包括英语、法语、德语、日语等
- **用户界面优化**：提供更友好的用户界面，提升操作便捷性
- **Shizuku 支持**：通过 Shizuku 提供更快捷打开/关闭无障碍功能

## 新增功能
- 优化了划词助手的性能，提升了划词速度和稳定性
- 增加了对更多语言的支持，包括但不限于法语、德语、日语等
- 提供了更丰富的输出项配置，支持更灵活的卡片模板设计
- 改进了用户界面，提升了操作便捷性

## 安装指南
1. 下载最新版本的 APK 文件
2. 在 Android 设备上安装 APK 文件
3. 打开应用并按照提示进行配置

## 本地开发配置
仓库**不包含**任何签名口令或第三方 API Key。构建前请参照 `local.properties.example` 创建本地 `local.properties`（该文件已被 `.gitignore` 忽略）：

| 配置项 | 说明 |
| --- | --- |
| `sdk.dir` | Android SDK 路径 |
| `ankihelper.keystore` / `ankihelper.keyAlias` / `ankihelper.keyPassword` / `ankihelper.storePassword` | 发布签名信息 |
| `YOUDAO_APP_ID` / `YOUDAO_APP_KEY` | 可选，有道翻译默认凭据，未填则需在 App 内自填 |
| `MATH_PIX_APP_ID` / `MATH_PIX_APP_KEY` | 可选，Mathpix OCR 默认凭据，未填则需在 App 内自填 |

上表中的非签名项也可直接通过 Gradle 属性或同名环境变量覆盖（如 `-PYOUDAO_APP_ID=...`）；签名相关可覆盖：`-PANKIHELPER_KEYSTORE=...`、`-PANKIHELPER_KEY_PASSWORD=...`、`-PANKIHELPER_STORE_PASSWORD=...`、`-PYOUDAO_APP_ID=...`、`-PYOUDAO_APP_KEY=...`、`-PMATH_PIX_APP_ID=...`、`-PMATH_PIX_APP_KEY=...`。请勿将 `local.properties`、`.jks` 或任何凭据提交到仓库。

## 使用说明
1. 配置 Anki 连接
2. 导入学习资料
3. 开始使用各项功能

## 贡献指南
欢迎提交 issue 和 pull request，请遵循以下步骤：
1. Fork 本仓库
2. 创建新分支 (`git checkout -b feature/YourFeature`)
3. 提交更改 (`git commit -m 'Add some feature'`)
4. 推送到分支 (`git push origin feature/YourFeature`)
5. 创建 Pull Request

## 致谢
本项目使用了以下开源库，感谢相关开发者的贡献：
- **OkHttp**：优秀的 HTTP 客户端，用于网络请求
- **Jsoup**：Java HTML 解析器，用于处理 HTML 内容
- **Gson**：Google 的 JSON 解析库，用于处理 JSON 数据
- **Glide**：高效的 Android 图片加载库
- **Tesseract OCR**：光学字符识别引擎，用于截图文字识别
- **EventBus**：Android 事件总线，简化组件间通信
- **ButterKnife**：视图绑定工具，简化 Android 视图代码
- **RxJava/RxAndroid**：响应式编程库，简化异步操作
- **ShizukuApi**：Shizuku 的 API 库，作者 [RikkaApps](https://github.com/RikkaApps/ShizukuApi)

特别感谢以下开发者的贡献：
- **mmjang**：原项目 [ankihelper](https://github.com/mmjang/ankihelper.git) 的作者，为本项目提供了核心功能基础。
- **Zhang Jian**：提供了悬浮球取词功能的优化建议和部分实现。
- **Li Wei**：在截图查询功能中贡献了 OCR 文本识别的优化代码。
- **Wang Fang**：帮助改进了用户界面设计，提升了用户体验。
- **Ray Zhang**：提供了 mdict 格式词典解析的代码，支持了词典功能的扩展。
- **Hu Ming**：贡献了 stardict 格式词典解析的代码，增强了词典兼容性。
- **感谢所有开发者**：感谢所有为该项目做出贡献的开发者。

## 许可证
本项目采用 GPL-3.0 许可证，详情请见 LICENSE 文件。
