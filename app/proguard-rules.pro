-keepclassmembers class com.youraiapp.** {
    @kotlinx.serialization.Serializable <fields>;
}

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}

-keep,includedescriptorclasses class com.youraiapp.**$$serializer { *; }
-keepclassmembers class com.youraiapp.** {
    *** Companion;
}

-keep class com.youraiapp.agent.models.** { *; }

-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

-dontwarn okhttp3.**
-dontwarn okio.**
