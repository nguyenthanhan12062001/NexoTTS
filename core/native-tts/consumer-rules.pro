-keep class com.nexo.tts.core.nativetts.NativeTtsBridge { *; }
-keep interface com.nexo.tts.core.nativetts.NativeAudioSink { *; }
-keep class * implements com.nexo.tts.core.nativetts.NativeAudioSink {
    public boolean onPcmChunk(float[], int);
}
-keep class com.nexo.tts.core.nativetts.NativeProbePayload* { *; }
-keep class com.nexo.tts.core.nativetts.ClonedVoiceRecord* { *; }
-keep class com.nexo.tts.core.nativetts.ClonedTurboVoiceRecord* { *; }
-keep @kotlinx.serialization.Serializable class com.nexo.tts.core.nativetts.** { *; }
-keep class com.nexo.tts.core.nativetts.**$$serializer { *; }
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
