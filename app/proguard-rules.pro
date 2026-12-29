# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /usr/local/Cellar/android-sdk/tools/proguard/proguard-android.txt

# Keep view binding classes (not strictly necessary, but avoids surprises with reflection)
-keep class com.studyguard.app.databinding.** { *; }
