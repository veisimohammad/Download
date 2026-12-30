# Keep the JNI/reflection-facing API of the native downloader wrappers.
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }

# Preserve native method names and signatures.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Room entities and generated database implementation are accessed through generated code.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Keep source/line information for useful crash diagnostics.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
