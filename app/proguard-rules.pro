# kotlinx.serialization の生成コードを残す
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class jp.miyavi.android.genericlauncher.** {
    *** Companion;
}
-keepclasseswithmembers class jp.miyavi.android.genericlauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}
