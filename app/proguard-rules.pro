# The alarm screen's player page calls these methods by name through
# WebView.addJavascriptInterface; R8 must keep them.
-keepclassmembers class app.clipalarm.RingActivity$PlayerBridge {
    @android.webkit.JavascriptInterface <methods>;
}
