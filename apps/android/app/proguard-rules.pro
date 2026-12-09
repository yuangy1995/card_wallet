# Project-specific R8 rules.

# Camera scanning depends on CameraX + ML Kit internals that are partly loaded
# through reflection/service discovery. Keep this path conservative so release
# minification does not break camera card scanning.
-keep class androidx.camera.** { *; }
-keep class androidx.camera.view.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.odml.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.firebase.encoders.** { *; }
-keep class com.google.android.datatransport.** { *; }
-keepnames class * extends com.google.mlkit.common.sdkinternal.ModelResource

# Keep Navigation3 NavKey routes and kotlinx.serialization serializers under R8 full mode.
-keep class * implements androidx.navigation3.runtime.NavKey { *; }
-keep class com.example.creditcard.Main { *; }
-keep class com.example.creditcard.CardReminders { *; }
-keep class com.example.creditcard.CardDetail { *; }
-keep class com.example.creditcard.CardDetail$** { *; }
-keep class com.example.creditcard.CardForm { *; }
-keep class com.example.creditcard.CardForm$** { *; }

# WorkManager 2.10.0 pulls room-runtime 2.6.1 whose consumer rule omits <init>(),
# causing AGP 9 R8 full mode to strip WorkDatabase_Impl.<init>() at app startup.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
