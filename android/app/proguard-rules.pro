# Default Android Proguard rules.
# App-specific keep rules go below.

# Kotlinx serialization — keep serializers generated via @Serializable.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keep,includedescriptorclasses class com.spendly.android.**$$serializer { *; }
-keepclassmembers class com.spendly.android.** {
    *** Companion;
}
-keepclasseswithmembers class com.spendly.android.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepattributes Signature
-keepattributes Exceptions
