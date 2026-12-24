-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class ua.zt.zturozklad.domain.model.** { *; }
-keepclassmembers class ua.zt.zturozklad.domain.model.** { *; }

# Вирізаємо debug/verbose/info логи з релізного APK, щоб дані не потрапляли в logcat
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
