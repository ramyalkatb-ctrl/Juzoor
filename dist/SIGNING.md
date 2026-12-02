# Juzoor 5.9.0 signing keystore / مفتاح توقيع جذور

This bundle contains the exact key that signed the release APK.
هذه الحزمة تحتوي على نفس المفتاح الذي وقّع نسخة الإصدار.

| Field / الحقل | Value / القيمة |
| --- | --- |
| Keystore / ملف المفتاح | `juzoor-release.jks` (PKCS#12) |
| Alias / الاسم | `juzoor` |
| Store password / كلمة مخزن المفاتيح | `juzoor2027` |
| Key password / كلمة المفتاح | `juzoor2027` |
| Certificate SHA-256 / بصمة الشهادة | `10fe3a89d76aa568fdb6ad0e3eb602cfcb03100cfc7875a59b3732a5efcaf76e` |

## Use / الاستخدام

1. Extract the project archive and keep `juzoor-release.jks` and
   `release.properties` in the project root.
2. Build normally:

```bash
./gradlew :juzoor:assembleRelease
# or, to refresh the APKs and every ZIP in dist/:
./juzoor/package.sh
```

To sign with an existing private keystore stored elsewhere:

```bash
JUZOOR_KEYSTORE=/secure/release.jks ./juzoor/auto-sign.sh
./gradlew :juzoor:assembleRelease
```

## Verify / التحقق

```bash
keytool -list -v -keystore juzoor-release.jks -storepass juzoor2027 -alias juzoor
apksigner verify --print-certs Juzoor-5.9.0-release.apk
```

## Important / مهم

The default Juzoor key is shared with the app's bundled test key so builds
stay upgradeable. Anyone who has this ZIP can sign an APK that the app's
certificate pin accepts. Generate a private keystore and point
`JUZOOR_KEYSTORE` at it before publishing to a store.

`package.sh` publishes this bundle automatically only when
`JUZOOR_KEYSTORE` is unset (the built-in key). When it points at a private
key the archives are skipped; pass `--ship-keystore` only if you really
intend to publish it. Never keep a private key at the default
`release.jks` path.

المفتاح الافتراضي مشترك مع مفتاح الاختبار المدمج في التطبيق حتى تظل التحديثات
قابلة للتثبيت فوق بعضها. أي شخص يملك هذه الحزمة يستطيع توقيع APK تقبله بصمة
التطبيق. أنشئ مفتاحاً خاصاً ووجّه `JUZOOR_KEYSTORE` إليه قبل النشر على متجر.

لا ينشر `package.sh` هذه الحزمة تلقائياً إلا عندما لا يتم تعيين
`JUZOOR_KEYSTORE` (المفتاح الافتراضي). عند توجيهه لمفتاح خاص يتم تخطي
الأرشيفات، ولا تُضمَّن إلا عند تمرير `--ship-keystore` صراحةً. لا تضع مفتاحاً
خاصاً في المسار الافتراضي `release.jks`.
