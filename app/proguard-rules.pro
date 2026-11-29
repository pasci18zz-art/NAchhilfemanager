# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class de.nachhilfemanager.app.**$$serializer { *; }
-keepclassmembers class de.nachhilfemanager.app.** { *** Companion; }
-keepclasseswithmembers class de.nachhilfemanager.app.** { kotlinx.serialization.KSerializer serializer(...); }

# PdfBox-Android
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.gemalto.jp2.**
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn javax.xml.**
