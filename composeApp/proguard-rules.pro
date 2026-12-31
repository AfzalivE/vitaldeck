# Keep VitalDeck models & kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.vitaldeck.app.domain.model.**$$serializer { *; }
-keepclassmembers class com.vitaldeck.app.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.vitaldeck.app.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep WorkManager worker constructors
-keep class com.vitaldeck.app.data.GadgetbridgeSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.vitaldeck.app.data.HealthConnectHistorySyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Health Connect client & records
-keep class androidx.health.connect.client.** { *; }

# Keep ML Kit GenAI Prompt API & AICore IPC bindings
-keep class com.google.mlkit.genai.** { *; }
-dontwarn com.google.mlkit.genai.**

