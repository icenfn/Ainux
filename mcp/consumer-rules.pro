# Ainux :mcp release rules. Tools are discovered reflectively by the MCP SDK, and the
# SDK/Ktor types are built up through kotlinx.serialization.

# --- Ainux MCP tool registry ---
-keep class com.ainux.mcp.** { *; }

# --- langchain4j @Tool annotations on AinuxTools methods ---
-keep class dev.langchain4j.agent.tool.** { *; }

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
