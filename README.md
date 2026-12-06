# PhotoTube-Droid

原生 Android / Jetpack Compose 相册客户端，基于 Android 16+（`minSdk = 36`）AGSL `RuntimeShader` 与本地 `AndroidLiquidGlass` 源码实现液态玻璃光学控件、水滴胶囊导航与双主题视觉系统。

## 服务器连接与安全

- 支持用户在 Debug 与 Release 中输入并持久化自定义 HTTP/HTTPS 服务器地址，不内置硬编码默认端点。
- 会话 Cookie 使用 AES-GCM 加密并严格限定在所选 `scheme/host/port` 精确来源；保留跨源与重定向防护，私密空间采用独立 `privateFork()` 会话与 `FLAG_SECURE` 窗口保护。

## 界面与视觉特性

- **液态玻璃光学引擎（`:liquid-ui`）**：球面凸透镜折射、色散、重力倾斜动态高光（`GlassTiltSensor`）、焦散按压形变、2D 水滴胶囊底栏（`LiquidBottomTabs`）与平滑滚动收缩/分离动效（`LiquidBrowseDock`）。
- **双主题与主题色**：支持跟随系统 / 浅色（Apple Photos 亮感） / 深色（纯 OLED `#07080C` 画布与 `#141416` 顶边微光卡片），内置 6 组高饱和主题色，提供 **晶透 / 磨砂** 预设与默认折叠的高级光学微调。
- **图库与相册**：紧凑按月瀑布流（`2.5dp` 间距、`tnum` 视频时长胶囊、骨架屏加载）、共享封面过渡动画、批量选择、组合筛选与底部玻璃搜索栏。
- **查看器与详情**：图片缩放、Live Photo 标记、视频手势 seek、底部胶片预览条、倍速菜单与 OLED 信息/EXIF/标签/人物面板。
- **资料库与服务管理**：3 列圆形人物网格、3 列回收站网格、私密空间、回忆与精选、标签库与规则扫描、文件夹浏览、重复照片、任务中心、AI 供应商/提示词/抽样调试、XMP 导出、无损裁切编辑与系统诊断。

## Agent 验证边界

开发与自动化验证严格遵循 [AGENTS.md](AGENTS.md)：
- Agent 仅允许使用合成夹具、隔离 `MockWebServer` 及用户授权的本地 `http://127.0.0.1:18474/api/v1`（生成测试媒体），禁止访问 NAS、其他局域网/生产服务、真机或旧私有会话。
- 仅授权 `emulator-5560`（`PhotoTube_Mock_Audit`），不得连接其他模拟器或真机；截图、录屏、日志与 APK 不纳入 Git。

## 本地构建与验证

依赖已缓存时可离线执行完整编译与单元测试：

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:compileReleaseKotlin
```

## 源码结构

- `app/src/main/java/com/yunai/phototube/ui/`：主界面、液态玻璃共享控件、媒体查看器、远程管理页与双主题系统。
- `app/src/main/java/com/yunai/phototube/data/`：数据模型、Repository、加密 Cookie 存储与精确来源请求守卫。
- `app/src/test/`、`app/src/androidTest/`：单元测试、合成夹具与隔离 UI 回归测试。
- `libraries/liquid-ui/`：AGSL 液态玻璃光学引擎与物理动效控件库。
- `libraries/backdrop/`：Android 构建适配。
- `third_party/AndroidLiquidGlass/`：上游源码快照（保留 Apache-2.0 许可证）。
