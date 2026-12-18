# kotlinx.serialization: keep generated serializers for the data model
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.lifora.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.lifora.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lifora.app.**$$serializer { *; }
