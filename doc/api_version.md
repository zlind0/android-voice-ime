# Android API 版本下限调查

调查日期：2026-11-27

## 结论

- 当前配置：`compileSdk = 37`、`targetSdk = 36`、`minSdk = 30`（Android 11）。
- **不改代码，最低就是 30**，降不下去。
- **改代码后，现实最低是 26（Android 8.0）**；`24/25` 能安装但 litertlm 的 native 库会出问题；`23` 是当前 AndroidX 的地板；想上 `21` 必须降级 AndroidX/Compose，不划算。

## 为什么现在必须是 30

不是第三方库卡的，是代码里有两处 API 30 的硬调用。

### 1. 截屏：`AccessibilityService.takeScreenshot()`

`app/src/main/java/com/litertime/android/accessibility/ScreenCaptureAccessibilityService.kt:46`

```kotlin
takeScreenshot(
    Display.DEFAULT_DISPLAY,
    mainExecutor,
    object : TakeScreenshotCallback { ... },
)
```

`takeScreenshot()`、`TakeScreenshotCallback`、`ScreenshotResult` 都是 **API 30** 才有的。低于 30 调用会直接 `NoSuchMethodError` / 类加载失败。`res/xml/accessibility_service_config.xml` 里的 `android:canTakeScreenshot="true"` 也是 API 30 属性。

### 2. 所有文件权限：`Environment.isExternalStorageManager()`

`app/src/main/java/com/litertime/android/ui/MainActivity.kt:363`、`379`、`477`

```kotlin
var hasAllFilesAccess by remember { mutableStateOf(Environment.isExternalStorageManager()) }
```

这个方法 **API 30** 才有。低于 30 打开设置页就会崩。配套的 `MANAGE_EXTERNAL_STORAGE`、`Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` 也都是 API 30 才存在的语义。

### 验证方式

临时把 `minSdk` 改成 24 跑了一遍 lint，得到 17 个 `NewApi` 错误，最高只到 **30**：

- 30：`isExternalStorageManager()`、`takeScreenshot()` / `ScreenshotResult`
- 29：`Bitmap.wrapHardwareBuffer()`
- 28：`Context.getMainExecutor()`
- 26：`startForegroundService()`、`NotificationChannel`

说明代码里没有隐藏的 API 31+ 硬依赖。验证完已把 `minSdk` 改回 30。

## 如果要把 minSdk 降下来

### 现实下限：26

降到 26 需要做这些改造：

1. **所有文件权限**
   - `isExternalStorageManager()` 加 `Build.VERSION.SDK_INT >= 30` 分支。
   - 26–29 用运行时 `WRITE_EXTERNAL_STORAGE`（清单里已经声明了，`maxSdkVersion=32`），或者只走 SAF。
   - 30+ 继续用 `MANAGE_EXTERNAL_STORAGE`。

2. **截屏**
   - 30+ 继续用无障碍 `takeScreenshot()`。
   - 26–29 用 `MediaProjection`（每次要用户授权，且不能截 secure window），或者在低版本隐藏“截屏纠错 / 截图指令”这两个 Gemma 功能。
   - `wrapHardwareBuffer()`（29）和 `getMainExecutor()`（28）跟着截屏分支一起处理。

3. **26 以下才需要处理的**
   - `startForegroundService()`、`NotificationChannel` 是 26，刚好不用动。

### 为什么不建议直接写 24

`litertlm-android:0.19.1` 的 AAR 清单写的是 `minSdk 24`，但它的 `liblitertlm_jni.so`：

- `.note.android.ident` 显示按 **API 26** 编译；
- 全局引用了 `AHardwareBuffer_allocate` / `AHardwareBuffer_release`，这两个是 **API 26** 的符号；
- `AHardwareBuffer_isSupported` 是 weak（API 29），所以 26/27/28 能加载，但 24/25 上 `System.loadLibrary` 就可能报 `cannot locate symbol AHardwareBuffer_allocate`。

所以 24 只是“能安装”，AI 功能实际跑不起来，不建议。

## 各依赖的实际下限

| 组件 | 声明 minSdk | 实际约束 |
| :--- | :--- | :--- |
| `litertlm-android:0.19.1` | 24 | native `.so` 按 API 26 编译，实际 26 |
| `sherpa-onnx:2.0.2` | 21 | `.so` 按 API 21 编译，无额外限制 |
| `core-ktx:1.19.1` / `activity:1.13.0` / `lifecycle:2.11.0` / Compose UI `1.12.1` | 23 | 当前 AndroidX 的地板 |
| `material3:1.4.0` / `recyclerview:1.4.0` / `okhttp:4.12` | 21 | 不构成限制 |

因此：

- **保留 litertlm + 改掉 API 30 调用 → 最低 26。**
- **去掉/替换 litertlm → 最低 23**（被 AndroidX 卡住）。
- **想支持 21 → 还要把 Compose/AndroidX 降到旧版本**（Compose 1.9 / core 1.16 / activity 1.10 等），维护成本高。
- 另外只打包了 `arm64-v8a` / `x86_64`，32 位设备本来就不支持，和 minSdk 无关。

## 建议

- 截屏和共享模型目录是核心功能的话，**保持 30 最稳**。
- 想扩大覆盖，就做 **26 + 运行时分支**，不要直接写 24。
- `targetSdk 36` 不用动，它和最低支持版本是两回事。
