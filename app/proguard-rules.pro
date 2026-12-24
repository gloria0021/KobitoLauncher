# kotlinx.serialization の生成コードを残す
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class jp.miyavi.android.kobitolauncher.** {
    *** Companion;
}
-keepclasseswithmembers class jp.miyavi.android.kobitolauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ML Kit GenAI（Gemini Nano）は、部品をマニフェストに書いたクラス名から探し、内部の protobuf をリフレクションで読む。
# 名前が変わると Generation.getClient() で落ちる（Gerbil で確認済みの決まりと同じ）
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep class com.google.firebase.components.** { *; }
