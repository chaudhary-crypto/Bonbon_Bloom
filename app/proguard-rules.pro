# R8 / Proguard Optimization Rules for Bonbon Bloom (Play Store Release Build)

# Clean deobfuscation mapping support in Google Play Console
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# Explicit @Keep annotation contract
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Google Play Billing 8.x
-keep class com.android.billingclient.api.** { *; }
-keep interface com.android.billingclient.api.** { *; }

# Google Mobile Ads (AdMob), User Messaging Platform (UMP) & Play Age Signals API
-keep public class com.google.android.gms.ads.** { public *; }
-keep public class com.google.android.ump.** { public *; }
-keep class com.google.android.play.agesignals.** { *; }
-dontwarn com.google.android.gms.ads.**
-dontwarn com.google.android.ump.**
-dontwarn com.google.android.play.agesignals.**

# Android Jetpack Room (Entities & DAOs)
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * {
    <fields>;
    <init>(...);
}
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**

# Android 15/16 Edge-to-Edge API preservation (prevents R8 from inlining EdgeToEdge.enable into MainActivity)
-keep class androidx.activity.EdgeToEdge { *; }
-keep class androidx.activity.EdgeToEdgeApi* { *; }
-keep class androidx.activity.SystemBarStyle { *; }
-keep class androidx.activity.SystemBarStyle$** { *; }

# Firebase Firestore, Auth, App Check, Custom Tabs & Credential Manager
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.Exclude *;
}
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.credentials.** { *; }
-keep class androidx.credentials.playservices.** { *; }
-keep class androidx.browser.customtabs.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.fido.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.recaptcha.** { *; }
-dontwarn org.conscrypt.**
-dontwarn java.lang.invoke.StringConcatFactory
-dontwarn com.google.android.recaptcha.**

# WorkManager Workers instantiated via reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Moshi & Retrofit
-keep class com.squareup.moshi.** { *; }
-keep interface com.squareup.moshi.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keepclassmembers,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# Sentry Crash & ANR Reporting SDK
-keepattributes LineNumberTable,SourceFile
-dontwarn io.sentry.**
-keep class io.sentry.** { *; }
-keep interface io.sentry.** { *; }

# Keep only persisted entity field names for Room/Firestore safety; allow full R8 obfuscation on game, UI, billing, ads, and security packages
-keepnames class com.example.data.UserProfile
-keepnames class com.example.data.LevelProgress
-keepnames class com.example.data.PurchaseRecord
-keepnames class com.example.data.LoginHistoryRecord
-keepnames class com.example.data.LeaderboardEntry
-keepclassmembers class com.example.data.UserProfile {
    <fields>;
    <init>(...);
}
-keepclassmembers class com.example.data.LevelProgress {
    <fields>;
    <init>(...);
}
-keepclassmembers class com.example.data.PurchaseRecord {
    <fields>;
    <init>(...);
}
-keepclassmembers class com.example.data.LoginHistoryRecord {
    <fields>;
    <init>(...);
}
-keepclassmembers class com.example.data.LeaderboardEntry {
    <fields>;
    <init>(...);
}
