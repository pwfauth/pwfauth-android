[English](README.md) · **العربية** · [Türkçe](README.tr.md) · [简体中文](README.zh-CN.md)

# تطبيق PWF Auth لأندرويد

مثال بلغة Kotlin وواجهة Jetpack Compose يوضّح كيف يسجّل العميل الدخول بمفتاح ترخيص أو حساب، وكيف يتابع التطبيق صلاحية الجلسة ويغلقها عندما ينهي الخادم الوصول.

[v1.3.0](https://github.com/pwfauth/pwfauth-android/releases/tag/v1.3.0) · [الترقية والتوقيع](MIGRATION.md) · [بوابة العملاء](https://pwfauth.com/customer) · [شرح بالفيديو](https://youtu.be/9el-Mx-jdGo)

<p align="center">
  <img src="docs/login.png" width="36%" alt="PWF Auth · Sign in">
  <img src="docs/overview.png" width="36%" alt="PWF Auth · لقطتان من محاكي Android 16. بيانات لوحة الترخيص تجريبية.">
</p>

لقطتان من محاكي Android 16. بيانات لوحة الترخيص تجريبية.

## تشغيل المثال

ثبّت JDK 21 ومنصّة Android SDK 36. افتح المجلد في Android Studio وشغّل التطبيق على Android 8.0 أو أحدث، أو استخدم أمر Gradle التالي.

```sh
git clone https://github.com/pwfauth/pwfauth-android.git
cd pwfauth-android
./gradlew :app:installDebug
```

Windows PowerShell · `.\gradlew.bat :app:installDebug`

في أول تجربة اترك `PWF_APP_SECRET` فارغًا. أدخل سرّ التطبيق المكوّن من 64 خانة سداسية عشرية من **App settings** على الهاتف. استخدم مفتاحًا أو حسابًا تجريبيًا من التطبيق نفسه. قد يربط تسجيل الدخول الجهاز بالترخيص.

## تجربة الميزات

1. من **Account** أنشئ حسابًا أو سجّل الدخول. تغيير كلمة المرور ينهي جلسات الحساب على كل الأجهزة. بدء التجربة المجانية يستهلك التجربة المتاحة للجهاز إذا فعّلها المطوّر.
2. انسخ رقم **Support ID** المكوّن من ثمانية أرقام عند ظهوره. احتفظ بمفتاحك وكلمة مرورك لنفسك. افتح **Customer portal** للاطّلاع على تفاصيل الأجهزة والتراخيص.
3. عند بلوغ حدّ الأجهزة يطلب خيار **Move license to this phone** موافقتك قبل فصل جميع الأجهزة. قد تنطبق فترة انتظار. سجّل الدخول مجددًا لربط الهاتف.
4. حدّث قائمة **Add-ons** أو فعّل إضافة بمفتاح تجريبي. أدخل اسم الملف في **Protected files**. يتحقق التطبيق من توقيع الرد وبصمة SHA-256 قبل فتح نافذة اختيار مكان الحفظ، ولا يشغّل الملف.
5. يقارن **Check for updates** إصدار المثال بالقناة المستقرّة لتطبيقك. إذا طلب الخادم إصدارًا أحدث، تنتهي الجلسة وتظهر رسالة تطلب التحديث.

## الاختبارات والدمج

يشغّل الأمر الأول الاختبارات المحلية ويبني نسخة إصدار غير موقّعة. يشغّل الثاني اختبارات الواجهة على محاكي أو هاتف اختبار متصل. تعتمد الاختبارات على بيانات تجريبية ولا تحتاج حساب عميل.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

[PWFLicense.kt](app/src/main/java/com/pwfauth/demo/PWFLicense.kt) · [AuthController.kt](app/src/main/java/com/pwfauth/demo/AuthController.kt) · [Session.kt](app/src/main/java/com/pwfauth/demo/Session.kt) · [ui](app/src/main/java/com/pwfauth/demo/ui)

[PWF Auth](https://pwfauth.com/) · [YouTube](https://www.youtube.com/@pwfauth) · [MIT](LICENSE)
