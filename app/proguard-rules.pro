# kotlinx.serialization の生成コードを残す
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class jp.miyavi.android.kobitolauncher.** {
    *** Companion;
}
-keepclasseswithmembers class jp.miyavi.android.kobitolauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}
