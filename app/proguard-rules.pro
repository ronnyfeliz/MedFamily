# MedFamily v1.0.1 — Reglas ProGuard / R8 para producción

# Mantener información de líneas para trazas legibles en diagnósticos
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Mantener atributos y metadatos requeridos por Kotlin y reflexión de Firestore
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses
-keep class kotlin.Metadata { *; }

# Modelos de datos deserializados mediante reflection por Cloud Firestore (.toObject / .set)
-keep class com.feliz.medfamilia.data.model.** { *; }
-keepclassmembers class com.feliz.medfamilia.data.model.** {
    public <init>(...);
    public *** get*(...);
    public *** is*(...);
    public void set*(...);
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}

# Enumeraciones serializadas por .name() / valueOf()
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Anotaciones de Firestore
-keep class com.google.firebase.firestore.PropertyName
-keep class com.google.firebase.firestore.IgnoreExtraProperties
-keep class com.google.firebase.firestore.DocumentId
-keep class com.google.firebase.firestore.ServerTimestamp
-keep class com.google.firebase.firestore.Exclude

# WorkManager y BroadcastReceivers / Services declarados en el Manifest
-keep class com.feliz.medfamilia.receiver.** { *; }
-keep class com.feliz.medfamilia.service.** { *; }
-keep class com.feliz.medfamilia.util.*Worker { *; }

# Referencia opcional vía reflexión a Crashlytics (no incluida en dependencias actuales)
-dontwarn com.google.firebase.crashlytics.**

# zxcvbn y dependencias Java estándar opcionales
-dontwarn java.lang.management.**
-dontwarn javax.annotation.**
-dontwarn com.nulabinc.zxcvbn.**
-keep class com.nulabinc.zxcvbn.** { *; }
