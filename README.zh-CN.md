[English](README.md) · [العربية](README.ar.md) · [Türkçe](README.tr.md) · **简体中文**

# PWF Auth 安卓示例

本示例使用 Kotlin 和 Jetpack Compose。客户可以用许可证或账号登录。应用会定期检查会话，并在服务器撤销访问权限时结束会话。

[v1.3.0](https://github.com/pwfauth/pwfauth-android/releases/tag/v1.3.0) · [升级与签名](MIGRATION.md) · [客户门户](https://pwfauth.com/customer) · [视频教程](https://youtu.be/9el-Mx-jdGo)

<p align="center">
  <img src="docs/login.png" width="36%" alt="PWF Auth · Sign in">
  <img src="docs/overview.png" width="36%" alt="PWF Auth · 截图来自 Android 16 模拟器，概览页面使用虚构数据。">
</p>

截图来自 Android 16 模拟器，概览页面使用虚构数据。

## 运行示例

安装 JDK 21 和 Android SDK Platform 36。在 Android Studio 中打开项目，在 Android 8.0 或更高版本的设备上运行，也可以使用以下 Gradle 命令。

```sh
git clone https://github.com/pwfauth/pwfauth-android.git
cd pwfauth-android
./gradlew :app:installDebug
```

Windows PowerShell · `.\gradlew.bat :app:installDebug`

首次运行时请将 `PWF_APP_SECRET` 留空。在手机上输入测试应用 **App settings** 中的 64 位十六进制应用密钥。使用该应用下的测试许可证或账号登录。登录可能会将设备绑定到许可证。

## 功能演示

1. 选择 **Account** 注册或登录。修改密码会结束该账号在所有设备上的会话。开发者启用试用后，开始试用会使用此设备的试用资格。
2. 如果页面显示八位 **Support ID**，可以复制给客服。请保管好许可证和密码。通过 **Customer portal** 查看设备和许可证详情。
3. 达到设备上限后，选择 **Move license to this phone**，确认后会解除所有设备的绑定。操作可能有冷却时间。重新登录以绑定当前手机。
4. 刷新 **Add-ons** 列表，或用测试密钥兑换附加功能。在 **Protected files** 输入资源名称。应用会验证响应签名和 SHA-256，然后打开系统文件选择器，不会执行文件。
5. **Check for updates** 会将示例版本与应用的稳定渠道进行比较。如果服务器要求使用新版本，当前会话会结束，应用会提示更新。

## 测试与集成

第一条命令运行本地测试并构建未签名的发布版。第二条命令在已连接的模拟器或测试手机上运行界面测试。测试使用示例数据，不需要客户账号。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

[PWFLicense.kt](app/src/main/java/com/pwfauth/demo/PWFLicense.kt) · [AuthController.kt](app/src/main/java/com/pwfauth/demo/AuthController.kt) · [Session.kt](app/src/main/java/com/pwfauth/demo/Session.kt) · [ui](app/src/main/java/com/pwfauth/demo/ui)

[PWF Auth](https://pwfauth.com/) · [YouTube](https://www.youtube.com/@pwfauth) · [MIT](LICENSE)
