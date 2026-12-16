**English** · [العربية](README.ar.md) · [Türkçe](README.tr.md) · [简体中文](README.zh-CN.md)

# PWF Auth for Android

This Kotlin and Jetpack Compose sample shows how to sign a customer in with a license key or account, keep the session active and close it when the server withdraws access.

[v1.3.0](https://github.com/pwfauth/pwfauth-android/releases/tag/v1.3.0) · [Migration and signing](MIGRATION.md) · [Customer portal](https://pwfauth.com/customer) · [Video guide](https://youtu.be/9el-Mx-jdGo)

<p align="center">
  <img src="docs/login.png" width="36%" alt="PWF Auth · Sign in">
  <img src="docs/overview.png" width="36%" alt="PWF Auth · Android 16 emulator. The overview uses fictional data.">
</p>

Android 16 emulator. The overview uses fictional data.

## Run the sample

Install JDK 21 and Android SDK Platform 36. Open this folder in Android Studio and run the app on Android 8.0 or later, or use the Gradle wrapper.

```sh
git clone https://github.com/pwfauth/pwfauth-android.git
cd pwfauth-android
./gradlew :app:installDebug
```

Windows PowerShell · `.\gradlew.bat :app:installDebug`

For a first run, leave `PWF_APP_SECRET` unset. Enter the 64 hexadecimal characters from your test app’s **App settings** on the phone. Sign in with a test key or an account from that app. A successful sign-in can link the device.

## What to try

1. Choose **Account** to register or sign in. Changing a password signs the account out on all devices. A free trial uses this device’s trial allowance if enabled.
2. Copy the eight-digit **Support ID** when available. Keep your key and password private. Use **Customer portal** for device and license details.
3. If the device limit is reached, **Move license to this phone** asks before unlinking every device. A cooldown may apply. Sign in again to link this phone.
4. Refresh **Add-ons** or redeem a test add-on key. Under **Protected files**, enter the resource name. The app verifies the signed response and SHA-256 before opening Android’s file picker. It never runs the file.
5. **Check for updates** compares the sample version with the stable channel of your configured app. If the server requires a new client, the current session ends and the user sees an update prompt.

## Tests and integration

The first command runs local tests and builds an unsigned release. The second runs Compose tests on a connected emulator or test phone. The tests use fixtures. No customer credentials are needed.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

[PWFLicense.kt](app/src/main/java/com/pwfauth/demo/PWFLicense.kt) · [AuthController.kt](app/src/main/java/com/pwfauth/demo/AuthController.kt) · [Session.kt](app/src/main/java/com/pwfauth/demo/Session.kt) · [ui](app/src/main/java/com/pwfauth/demo/ui)

[PWF Auth](https://pwfauth.com/) · [YouTube](https://www.youtube.com/@pwfauth) · [MIT](LICENSE)
