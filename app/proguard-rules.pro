# The alarm screen's player page calls these methods by name through
# WebView.addJavascriptInterface; R8 must keep them, whatever their class is called.
-keepclassmembers class app.clipalarm.** {
    @android.webkit.JavascriptInterface <methods>;
}

# Card backgrounds name this drawable by class in XML (<drawable class="...">); Android
# creates it by reflection, so R8 must keep the class and its constructor.
-keep public class app.clipalarm.Frost {
    public <init>();
}
