# Add project specific ProGuard rules here.
-keepclassmembers class com.tailorflow.app.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
