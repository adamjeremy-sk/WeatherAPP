# Keep generic signatures and runtime annotations required by Gson
-keepattributes Signature
-keepattributes *Annotation*

# Gson TypeToken and its anonymous subclasses (List/Map type capture)
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }

# Gson UnsafeAllocator references sun.misc.Unsafe, absent on Android
-dontwarn sun.misc.**

# Keep KXml and XmlPull parser used in CAP-CP alert parsing
-keep class org.xmlpull.v1.** { *; }
-keep class org.kxml2.io.KXmlParser { *; }

# Prevent R8 build aborts on OkHttp/Okio platform reflection warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.*
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Retrofit reads what a suspend function returns from the type argument of its Continuation parameter, and what
# a Response holds from Response's own. R8 removes the type arguments of classes that no rule keeps, and then every
# MeteoGate request fails, in release builds only. Retrofit ships such rules since 2.10; these make sure of it.
-keep,allowoptimization,allowshrinking,allowobfuscation class kotlin.coroutines.Continuation
-keep,allowoptimization,allowshrinking,allowobfuscation class retrofit2.Response

# WorkManager workers
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Strip debug and verbose logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
