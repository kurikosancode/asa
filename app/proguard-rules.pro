# kotlinx.serialization: keep generated serializers for the persisted state model
-keepattributes *Annotation*, InnerClasses, EnclosingMethod
-dontnote kotlinx.serialization.**
-keepclassmembers class com.asa.alarm.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,allowobfuscation class com.asa.alarm.data.** { *; }
-keep class *$$serializer { *; }
