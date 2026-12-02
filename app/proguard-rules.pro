# Keep Retrofit service interfaces and annotations
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**

# Keep Moshi DTOs and Kotlin reflection/codegen adapters
-keep class com.example.data.remote.dto.** { *; }
-keep class com.example.data.remote.ai.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# Keep Kotlinx Serialization @Serializable DTOs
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
}

# Keep Room projection tuples and entities
-keep class com.example.data.local.dao.*Tuple { *; }
-keep class com.example.data.local.entity.** { *; }

# Keep OkHttp / Conscrypt optional platform warnings suppressed
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
