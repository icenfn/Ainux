# Ainux release rules (R8 full mode). Keep rules are intentionally narrow: only what is loaded
# reflectively or through generated code.

# --- ARouter: generated route tables are loaded by class name ---
-keep class com.alibaba.android.arouter.** { *; }
-keep @com.alibaba.android.arouter.facade.annotation.Route class * { *; }
-keep class * implements com.alibaba.android.arouter.facade.IRouteRoot { *; }
-keep class * implements com.alibaba.android.arouter.facade.IRouteGroup { *; }
-keep class * implements com.alibaba.android.arouter.facade.IProvider { *; }
-keep class * implements com.alibaba.android.arouter.facade.template.IProvider { *; }

# --- Room ---
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep @androidx.room.DatabaseView class * { *; }

# --- kotlinx.serialization (MCP SDK types) ---
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisible*Annotations, EnclosingMethod
-keepclassmembers class io.modelcontextprotocol.kotlin.sdk.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.modelcontextprotocol.kotlin.sdk.**$$serializer { *; }
-keepclassmembers class kotlinx.serialization.json.** { *; }

# --- Ktor CIO server / SSE ---
-keep class io.ktor.server.cio.** { *; }
-keep class io.ktor.server.sse.** { *; }
-keep class io.ktor.utils.io.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.coroutines.debug.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-keep class io.github.oshai.kotlinlogging.** { *; }

# --- langchain4j (builders and HTTP client are resolved reflectively in places) ---
-keep class dev.langchain4j.model.openai.** { *; }
-keep class dev.langchain4j.model.chat.** { *; }
-keep class dev.langchain4j.http.client.** { *; }
-keep class dev.langchain4j.data.message.** { *; }
-keep class dev.langchain4j.agent.tool.** { *; }
-dontwarn dev.langchain4j.**

# --- usb-serial-for-android: drivers are instantiated by the prober ---
-keep class com.hoho.android.usbserial.driver.** { *; }

# --- OkHttp / Okio ---
-dontwarn okhttp3.**
-dontwarn okio.**

# --- Ainux: keep the tool registry and session entry points ---
-keep class com.ainux.mcp.** { *; }
-keep class com.ainux.terminal.TerminalSession { *; }
-keep class com.ainux.linux.LinuxManager { *; }

# --- ARouter references javax.lang.model (annotation processing API, absent on Android) ---
-dontwarn javax.lang.model.**
-dontwarn javax.annotation.processing.**

# --- langchain4j provider modules (model config page) ---
-keep class dev.langchain4j.model.anthropic.** { *; }
-keep class dev.langchain4j.model.mistralai.** { *; }
-keep class dev.langchain4j.model.ollama.** { *; }
-keep class dev.langchain4j.model.localai.** { *; }
-keep class dev.langchain4j.model.huggingface.** { *; }
-keep class dev.langchain4j.community.model.zhipu.** { *; }

# --- Zhipu module dependencies: JJWT looks its JSON serializer up reflectively, Guava is optional ---
-keep class io.jsonwebtoken.** { *; }
-keep interface io.jsonwebtoken.** { *; }
-dontwarn io.jsonwebtoken.**
-dontwarn com.google.guava.**
-dontwarn com.google.errorprone.**
-dontwarn com.google.j2objc.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
