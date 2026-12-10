# 第三方声明与素材核查

## 项目与服务

本仓库仅为自填 API 版本。彩云天气、和风天气、Android、ColorOS 等名称属于其相应权利人；本应用不代表这些服务的官方客户端。
API 使用权、套餐与数据再展示条件由相应服务决定，软件许可证不授予第三方 API 使用权。
个人版使用过的七张天气源品牌字标 PNG 未纳入本仓库；自填版本使用文字标注数据来源。

## 直接依赖

以下说明为直接依赖索引，不代替各版本及其传递依赖的完整许可证；原始著作权和许可文本仍适用。
通用许可证文本随仓库保存在 `third-party/licenses/`。上游特有的 NOTICE/著作权声明仍须保留，不以通用许可文本替代。

| 依赖 | 上游 | 许可索引 |
| --- | --- | --- |
| AndroidX Activity / AppCompat / ConstraintLayout / Core / ViewPager2 / SwipeRefreshLayout / WorkManager / DataStore | https://android.googlesource.com/platform/frameworks/support/ | Apache-2.0 |
| Material Components for Android | https://github.com/material-components/material-components-android | Apache-2.0 |
| Retrofit / converter-gson | https://github.com/square/retrofit | Apache-2.0；Gson 保留自身声明 |
| AndroidSVG | https://github.com/BigBadaboom/androidsvg | Apache-2.0 |
| kotlinx.coroutines | https://github.com/Kotlin/kotlinx.coroutines | Apache-2.0 |
| EdDSA-Java | https://github.com/str4d/ed25519-java | CC0-1.0 |
| JUnit 4（测试） | https://github.com/junit-team/junit4 | EPL-1.0 |
| Gradle Wrapper | https://github.com/gradle/gradle | Apache-2.0 |
| OPPO View Seamless（仅 compileOnly） | Maven 坐标 com.oplus.animation:viewseamless:1.0.0 | 仅编译引用，运行实现由支持设备提供；不在仓库分发 AAR 或系统实现 |

## 图像和 SVG

API 配置教程使用彩云科技与和风天气的官网及控制台截图，标明操作位置。账号、专属域名和凭据等私人字段已在截图导出前遮盖。

维护者提供的天气图标来源：iconfont（阿里巴巴矢量图标库），作者 **桑榆菲碗**，图标集 **天气图标**：
https://www.iconfont.cn/collections/detail?cid=53861 。作者与图标集名称已于 2026-10-23 通过该网站公开接口核对。

维护者确认原作者允许将天气 SVG 随非商用 APK 在 GitHub 公开分发，1.7 发布包将 76 个天气 SVG 嵌入 APK 并保留署名。原 SVG 在公开源码中分发及再授权的范围尚未确认，87 个旧天气和生活建议 SVG 保持排除在公开工程及其 Git 历史之外。
**这批图标不在本项目 GPL-3.0-only 的重新授权范围内，保留原作者版权及适用限制。署名和不收费不能代替完整再分发许可。**

默认公开构建使用 `PublicWeatherIconRenderer.kt` 内新编写的基础几何图形，不含原 SVG 路径或像素。生活建议当前由程序绘制，并不读取旧的 life_advice SVG。
带原天气 SVG 的 APK 从具备相应授权的仓库外目录合并素材。
应用图标及其他派生资源的完整来源核验仍不等同于已完成全面权利审计。
更完整的核对状态见 [docs/ICON_SOURCES.md](docs/ICON_SOURCES.md)。本记录不是法律合规结论。
