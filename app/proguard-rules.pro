# Ainux release rules (R8 full mode). Keep rules are intentionally narrow: only what is loaded
# reflectively or through generated code. Module-specific rules (Room, MCP SDK, Ktor,
# langchain4j, TerminalSession, LinuxManager) live in each module's consumer-rules.pro
# and are merged in automatically.

# --- ARouter: generated route tables are loaded by class name ---
-keep class com.alibaba.android.arouter.** { *; }
-keep @com.alibaba.android.arouter.facade.annotation.Route class * { *; }
-keep class * implements com.alibaba.android.arouter.facade.IRouteRoot { *; }
-keep class * implements com.alibaba.android.arouter.facade.IRouteGroup { *; }
-keep class * implements com.alibaba.android.arouter.facade.IProvider { *; }
-keep class * implements com.alibaba.android.arouter.facade.template.IProvider { *; }

# --- usb-serial-for-android: drivers are instantiated by the prober ---
-keep class com.hoho.android.usbserial.driver.** { *; }

# --- OkHttp / Okio ---
-dontwarn okhttp3.**
-dontwarn okio.**

# --- ARouter references javax.lang.model (annotation processing API, absent on Android) ---
-dontwarn javax.lang.model.**
-dontwarn javax.annotation.processing.**
