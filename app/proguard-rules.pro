# Firebase / Firestore model reflection is not used (maps only), so defaults suffice.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.errorprone.annotations.**
