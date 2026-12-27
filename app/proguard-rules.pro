# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.cybermate.app.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.cybermate.app.update.**$$serializer { *; }
-keepclassmembers class com.cybermate.app.model.** {
    *** Companion;
}
-keepclassmembers class com.cybermate.app.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.cybermate.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.cybermate.app.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.cybermate.app.model.** { *; }
-keep class com.cybermate.app.update.** { *; }
-keep class com.cybermate.app.data.**$$serializer { *; }
-keep class com.cybermate.app.data.CyberMateBackupBundle { *; }
-keep class com.cybermate.app.data.UsageStats { *; }

# Android Components & WorkManager
-keep class com.cybermate.app.automation.** { *; }
-keep class com.cybermate.app.widget.** { *; }
-keep class com.cybermate.app.tile.** { *; }
-keep class com.cybermate.app.accessibility.** { *; }
-keep class com.cybermate.app.notification.** { *; }
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.mlkit.**
-dontwarn com.google.zxing.**
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.mlkit.common.internal.** { *; }
