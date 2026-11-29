# Nemotron TV R8 rules

# Gson models
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keep class com.nemotron.tv.data.model.** { *; }
-keepclassmembers class com.nemotron.tv.data.model.** { <fields>; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keep class com.google.gson.internal.** { *; }

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room ships consumer rules; WorkManager and Media3 ship their own rules.
-dontwarn java.lang.invoke.StringConcatFactory
