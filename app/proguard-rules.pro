# ============================================================================
# NexoTTS Release R8 / ProGuard Configuration
# ============================================================================

# Preserve stack trace line numbers & anonymize source file names for crash logs
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# ----------------------------------------------------------------------------
# 1. Native JNI Bridge (libnexo_tts.so) & ONNX Runtime (ai.onnxruntime)
# ----------------------------------------------------------------------------
-keep class com.nexo.tts.core.nativetts.NativeTtsBridge { *; }
-keep interface com.nexo.tts.core.nativetts.NativeAudioSink { *; }
-keep class * implements com.nexo.tts.core.nativetts.NativeAudioSink {
    public boolean onPcmChunk(float[], int);
}
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# ----------------------------------------------------------------------------
# 2. Kotlinx Serialization & Navigation Compose @Serializable routes/models
# ----------------------------------------------------------------------------
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
    @kotlinx.serialization.SerialName <methods>;
}
-keep,includedescriptorclasses class com.nexo.tts.core.model.**$$serializer { *; }
-keepclassmembers class com.nexo.tts.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.nexo.tts.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.nexo.tts.core.model.** { *; }
-keep class com.nexo.tts.core.nativetts.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.nexo.tts.core.nativetts.** { *; }
-keep class com.nexo.tts.core.data.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.nexo.tts.core.data.** { *; }
-keep class com.example.Route* { *; }
-keep class com.example.Route*$$serializer { *; }

# ----------------------------------------------------------------------------
# 3. Android Components, Room & WorkManager (R8 Full Mode)
# ----------------------------------------------------------------------------
-keep class com.example.NexoTtsApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.service.NexoSystemTtsService { *; }
-keep class com.example.service.NexoPlaybackService { *; }
-keep class com.example.service.SynthesisQueueService { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class * extends androidx.room.migration.AutoMigrationSpec {
    public <init>();
}
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class androidx.work.impl.WorkDatabase_AutoMigration_* { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.nexo.tts.core.data.ModelDownloadWorker { *; }

# ----------------------------------------------------------------------------
# 4. Networking (OkHttp / Retrofit) & Coroutines
# ----------------------------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# ----------------------------------------------------------------------------
# 5. Document Extraction (PDFBox-Android / Apache Commons Compress / BouncyCastle)
# ----------------------------------------------------------------------------
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**
