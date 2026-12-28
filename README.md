# five 桌面（five-desktop）

为长城 GWM 车机（Android 11 / arm64 / 1920×1080）定制的第三方桌面 APK，包名 `com.five.carhome`，纯原生 Java 实现，不依赖 React Native。

## 功能

- **桌面**：地图桌面 / 壁纸桌面两种布局；顶部不遮挡车机原栏；「全部应用」抽屉；常驻 Dock。
- **外观 v7「山河」**：7 套主题家族（山河 / 青瓷 / 大漠 / 冰川 / 越野 / 琥珀夜驾 / 森野）× 日 / 夜，跟随系统或大灯自动切换；应用图标与设置页主标为「五 · 山河」。
- **车控**：通过 GWM Adapter 数据总线读取车况并控制车窗、天窗、遮阳帘、后视镜折叠、充电口盖等（只读 + 白名单写入）。
- **音乐卡片**：原厂多媒体协议（`com.gwm.app.media.action.session`）直连网易云 / 蓝牙音乐等；QQ 音乐等标准 MediaSession 应用通过「通知使用权」接入；显示歌名 / 歌手 / 封面，支持播放暂停、上下曲、拖动进度。
- **地图卡片**：高德桌面小组件；点击整卡直接进导航（含冷启动重试看门狗）。
- **车况信息**：40+ 项车况信号一屏展示（挡位、车速、胎压、续航、充电、车窗等）。
- **场景 / 驾驶与安全**：场景切换、行车锁、车牌限行提醒。
- **设置中心**：桌面布局 / 外观主题 / 车辆信息 / 驾驶与安全 / 关于与反馈；一键全量导出诊断日志；分享车辆信息与反馈邮箱。

## 构建

环境：JDK 17、Android SDK（compileSdk 35、build-tools 35.0.0）。

```bash
./gradlew :carhome:assembleRelease
```

产物：`carhome/build/outputs/apk/release/five-desktop-v<versionName>.apk`。

### 签名（可选）

在项目根目录放 `keystore.properties`（已被 `.gitignore` 忽略）：

```properties
MYAPP_UPLOAD_STORE_FILE=/path/to/your.keystore
MYAPP_UPLOAD_STORE_PASSWORD=******
MYAPP_UPLOAD_KEY_ALIAS=******
MYAPP_UPLOAD_KEY_PASSWORD=******
```

未提供时 release 产物为未签名 APK。

## 目录结构

```
carhome/
  build.gradle
  src/main/AndroidManifest.xml
  src/main/java/com/five/carhome/
    HomeActivity.java          桌面主界面
    SettingsActivity.java      设置中心
    core/                      主题 / 调色板 / 车控总线 / 车况 / 日志 / 导出 等
    media/                     原厂媒体协议客户端、MediaHub 多源调度、通知监听兜底
    view/                      桌面卡片与控件（Dock、音乐卡、地图卡、车控中心、LogoView 等）
    map/                       高德插件视图加载
  src/main/res/                图标、矢量图、微信二维码等资源
```

## 说明

- 仅适用于长城 GWM 车机：依赖原厂 GWM Adapter 数据总线（`gwm_adapter`）、高德地图桌面小组件、原厂媒体协议服务等系统能力。
- 作为桌面使用需在系统设置中设为默认主屏幕（应用声明了 `HOME` intent-filter）。
- 当前版本：1.0.24（versionCode 24）。
