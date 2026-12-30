# Add project specific ProGuard rules here.
# Keep line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep generic signatures, annotations, and inner classes for Room, Lifecycle, Firebase & Moshi
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod

# Room Database, Entities, DAOs and generated _Impl classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.local.** { *; }

# Keep ViewModels & factories
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class com.example.ui.viewmodel.** { *; }

# Keep Domain & Firestore models
-keep class com.example.domain.** { *; }
-keep class com.example.data.firestore.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }

# OkHttp / Retrofit / Coroutines
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepclassmembers,allowobfuscation class * {
    @retrofit2.http.* <methods>;
}

# Firebase App Check / AI Logic / Auth
-dontwarn com.google.firebase.**
-keep class com.google.firebase.Timestamp { *; }
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
