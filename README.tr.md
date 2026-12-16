[English](README.md) · [العربية](README.ar.md) · **Türkçe** · [简体中文](README.zh-CN.md)

# Android için PWF Auth

Bu Kotlin ve Jetpack Compose örneğinde müşteriler lisans anahtarı veya hesapla giriş yapar. Uygulama oturumu düzenli olarak denetler ve sunucu erişimi sonlandırdığında kapatır.

[v1.3.0](https://github.com/pwfauth/pwfauth-android/releases/tag/v1.3.0) · [Geçiş ve imzalama](MIGRATION.md) · [Müşteri portalı](https://pwfauth.com/customer) · [Video](https://youtu.be/9el-Mx-jdGo)

<p align="center">
  <img src="docs/login.png" width="36%" alt="PWF Auth · Sign in">
  <img src="docs/overview.png" width="36%" alt="PWF Auth · Android 16 emülatörü. Genel bakış ekranında örnek veriler kullanıldı.">
</p>

Android 16 emülatörü. Genel bakış ekranında örnek veriler kullanıldı.

## Örneği çalıştırma

JDK 21 ve Android SDK Platform 36’yı kurun. Klasörü Android Studio ile açarak uygulamayı Android 8.0 veya daha yeni bir cihazda çalıştırın. Gradle komutunu da kullanabilirsiniz.

```sh
git clone https://github.com/pwfauth/pwfauth-android.git
cd pwfauth-android
./gradlew :app:installDebug
```

Windows PowerShell · `.\gradlew.bat :app:installDebug`

İlk denemede `PWF_APP_SECRET` alanını boş bırakın. Test uygulamanızın **App settings** sayfasındaki 64 haneli onaltılık uygulama sırrını telefona girin. Aynı uygulamadaki test anahtarı veya hesapla giriş yapın. Giriş işlemi cihazı lisansa bağlayabilir.

## Denenecek işlemler

1. **Account** üzerinden hesap açın veya giriş yapın. Parolayı değiştirmek tüm cihazlardaki oturumları kapatır. Ücretsiz deneme etkinse başlattığınızda cihazın deneme hakkı kullanılır.
2. Görünüyorsa sekiz haneli **Support ID** değerini kopyalayın. Lisans anahtarınızı ve parolanızı paylaşmayın. **Customer portal** cihazları ve lisansları gösterir.
3. Cihaz sınırına ulaşırsanız **Move license to this phone** tüm cihazları ayırmadan önce onay ister. Bekleme süresi uygulanabilir. Telefonu bağlamak için tekrar giriş yapın.
4. **Add-ons** listesini yenileyin veya test anahtarıyla bir eklentiyi etkinleştirin. **Protected files** bölümünde kaynak adını girin. Uygulama imzayı ve SHA-256 değerini denetleyip kayıt penceresini açar. Dosyayı çalıştırmaz.
5. **Check for updates**, örnek sürümünü uygulamanızın kararlı kanalıyla karşılaştırır. Sunucu daha yeni bir istemci istediğinde oturum kapanır ve güncelleme uyarısı görünür.

## Testler ve entegrasyon

İlk komut yerel testleri çalıştırır ve imzasız sürümü derler. İkinci komut bağlı emülatörde veya test telefonunda arayüzü sınar. Testler müşteri hesabı gerektirmez.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

[PWFLicense.kt](app/src/main/java/com/pwfauth/demo/PWFLicense.kt) · [AuthController.kt](app/src/main/java/com/pwfauth/demo/AuthController.kt) · [Session.kt](app/src/main/java/com/pwfauth/demo/Session.kt) · [ui](app/src/main/java/com/pwfauth/demo/ui)

[PWF Auth](https://pwfauth.com/) · [YouTube](https://www.youtube.com/@pwfauth) · [MIT](LICENSE)
