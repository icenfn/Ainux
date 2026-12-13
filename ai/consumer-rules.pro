# Ainux :ai release rules. langchain4j builders and HTTP clients are resolved
# reflectively in places.

-keep class dev.langchain4j.model.openai.** { *; }
-keep class dev.langchain4j.model.chat.** { *; }
-keep class dev.langchain4j.model.anthropic.** { *; }
-keep class dev.langchain4j.model.mistralai.** { *; }
-keep class dev.langchain4j.model.ollama.** { *; }
-keep class dev.langchain4j.model.localai.** { *; }
-keep class dev.langchain4j.model.huggingface.** { *; }
-keep class dev.langchain4j.community.model.zhipu.** { *; }
-keep class dev.langchain4j.http.client.** { *; }
-keep class dev.langchain4j.data.message.** { *; }
-dontwarn dev.langchain4j.**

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

# --- OkHttp / Okio ---
-dontwarn okhttp3.**
-dontwarn okio.**
