# Keep all Android components explicitly declared in AndroidManifest.xml
-keep public class com.blacklauncher.app.ui.LauncherActivity { *; }
-keep public class com.blacklauncher.app.ui.SettingsActivity { *; }
-keep public class com.blacklauncher.app.ui.OledBlackoutActivity { *; }
-keep public class com.blacklauncher.app.ui.PinRequestActivity { *; }
-keep public class com.blacklauncher.app.services.BlackNotificationListener { *; }
-keep public class com.blacklauncher.app.services.BlackGestureAccessibilityService { *; }

# Keep custom View subclasses instantiated from code or inflation
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Keep Kotlin Coroutines internals cleanly
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
