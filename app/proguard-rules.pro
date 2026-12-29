# Preserve line numbers for Crashlytics and debugging
-keepattributes SourceFile,LineNumberTable

# Hide original source file names
-renamesourcefileattribute SourceFile

# Gson: Preserve generic type information and annotations
-keepattributes Signature
-keepattributes *Annotation*

# Preserve Gson classes implementing TypeAdapter
-keep class * extends com.google.gson.TypeAdapter

# Preserve Gson classes implementing JsonSerializer/JsonDeserializer
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# Suppress optional Google Protobuf class warning
-dontwarn com.google.protobuf.java_com_google_android_gmscore_sdk_target_granule__proguard_group_gtm_N1281923064GeneratedExtensionRegistryLite$Loader