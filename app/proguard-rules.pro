# Keep Retrofit service interfaces and annotations
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**

# Keep Moshi codegen adapters (looked up reflectively by Class.forName) without blanket-keeping DTOs
-keep class com.example.data.remote.dto.*JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keepclassmembers,allowobfuscation class com.example.data.remote.dto.** {
    @com.squareup.moshi.Json <fields>;
}

# Keep Kotlinx Serialization generated serializers and companion hooks for AI & Backup DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.data.remote.ai.**$$serializer { *; }
-keepclassmembers class com.example.data.remote.ai.** {
    *** Companion;
    public static kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.data.backup.**$$serializer { *; }
-keepclassmembers class com.example.data.backup.** {
    *** Companion;
    public static kotlinx.serialization.KSerializer serializer(...);
}

# Room DAOs access entities/tuples directly in generated code; keep only minimal reflective safety
-keepclassmembers,allowobfuscation class com.example.data.local.dao.*Tuple {
    <init>(...);
}
-keepclassmembers,allowobfuscation class com.example.data.local.dao.ReadingQuizMeta {
    <init>(...);
}
-keepclassmembers,allowobfuscation class com.example.data.local.dao.ReadingMergeMeta {
    <init>(...);
}
-keepclassmembers,allowobfuscation class com.example.data.local.dao.VocabularyDedupKey {
    <init>(...);
}
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}

# Keep OkHttp / Conscrypt optional platform warnings suppressed
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
