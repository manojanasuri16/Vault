-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.vault.docs.**$$serializer { *; }
-keepclassmembers class com.vault.docs.** { *** Companion; }
-keepclasseswithmembers class com.vault.docs.** { kotlinx.serialization.KSerializer serializer(...); }

# TDLib: JNI looks classes and fields up by name
-keep class org.drinkless.tdlib.** { *; }
