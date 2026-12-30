# Proguard rules for TelaView and UVCAndroid

-keep class com.herohan.uvcapp.** { *; }
-keep class com.serenegiant.usb.** { *; }
-keepclassmembers class * implements com.serenegiant.usb.IButtonCallback {*;}
-keepclassmembers class * implements com.serenegiant.usb.IFrameCallback {*;}
-keepclassmembers class * implements com.serenegiant.usb.IStatusCallback {*;}
-keep class com.serenegiant.widget.** { *; }

-dontwarn com.serenegiant.**
-dontwarn com.herohan.**
