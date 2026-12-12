# The instrumented tests run against the debug build. AGP leaves out of the test APK every library the app already has
# (profileinstaller brings these three), so AndroidX Test uses the app's copy, which R8 shrinks to what the app needs:
# without these rules ListenableFuture is gone and every test stops at start with NoClassDefFoundError.
-keep interface com.google.common.util.concurrent.ListenableFuture { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class androidx.tracing.** { *; }
# The lifecycle regression observes the real Home's request and gates its existing worker, without replacing either.
-keepclassmembers class org.ganimede.launcher.MainActivity { *** list; }
-keepclassmembers class org.ganimede.launcher.AppList { *** web; }
-keepclassmembers class org.ganimede.launcher.WebSuggestions { *** WORK; *** handler; *** stop; }
