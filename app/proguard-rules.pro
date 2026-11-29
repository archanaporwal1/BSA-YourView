# Google Play Store R8 Shrinking & Release Obfuscation Rules for BSA-YourView

# Preserve stack trace line numbers for Play Console crash symbolication (paired with mapping.txt)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod

# PDFBox Android & optional BouncyCastle / AWT references
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# Room local database entities & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Firebase AI Logic & App Check
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-dontwarn com.google.firebase.ai.**
-dontwarn com.google.firebase.appcheck.**

# Kotlin Coroutines
-dontwarn kotlinx.coroutines.**
