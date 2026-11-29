# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Preserve Firestore POJOs and zero-argument constructors used by DocumentSnapshot.toObject()
-keepclassmembers class com.example.data.remote.Firestore* {
    <init>(...);
    <fields>;
    public <methods>;
}

# Preserve Retrofit service interface & Moshi DTOs/adapters
-keep interface com.example.data.remote.ExamnexApiService { *; }
-keep class com.example.data.remote.*Dto { *; }
-keep class com.example.data.remote.*DtoJsonAdapter { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-dontwarn okhttp3.**
-dontwarn okio.**
