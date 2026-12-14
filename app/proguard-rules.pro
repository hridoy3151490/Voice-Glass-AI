-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.voiceglass.app.core.speech.**$$serializer { *; }
-keepclassmembers class com.voiceglass.app.core.speech.** { *** Companion; }
-keep,includedescriptorclasses class com.voiceglass.app.core.model.**$$serializer { *; }
-keepclassmembers class com.voiceglass.app.core.model.** { *** Companion; }
