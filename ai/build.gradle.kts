plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ainux.ai"
    compileSdk = 35

    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    api(project(":data"))
    api(project(":mcp"))

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Android needs the okhttp-android artifact; the JVM artifact (okhttp-jvm) arrives transitively
    // from langchain4j and would duplicate every okhttp3 class in the APK.
    implementation("com.squareup.okhttp3:okhttp-android:5.1.0")
    configurations.all {
        exclude(group = "com.squareup.okhttp3", module = "okhttp-jvm")
        // java.net.http does not exist on Android; every langchain4j module must use the OkHttp client.
        exclude(group = "dev.langchain4j", module = "langchain4j-http-client-jdk")
    }

    implementation("dev.langchain4j:langchain4j-kotlin:1.25.0-beta35")
    implementation("dev.langchain4j:langchain4j-core:1.25.0")
    implementation("dev.langchain4j:langchain4j-open-ai:1.25.0") {
        // java.net.http does not exist on Android; the OkHttp HTTP client is used instead.
        exclude(group = "dev.langchain4j", module = "langchain4j-http-client-jdk")
    }
    implementation("dev.langchain4j:langchain4j-http-client-okhttp:1.25.0-beta35")
    // Additional providers of the model configuration page. They all use the OkHttp client because
    // langchain4j-http-client-jdk is excluded above (java.net.http does not exist on Android).
    implementation("dev.langchain4j:langchain4j-anthropic:1.25.0")
    implementation("dev.langchain4j:langchain4j-mistral-ai:1.25.0")
    implementation("dev.langchain4j:langchain4j-ollama:1.25.0")
    implementation("dev.langchain4j:langchain4j-local-ai:1.25.0-beta35")
    implementation("dev.langchain4j:langchain4j-hugging-face:1.25.0-beta35")
    implementation("dev.langchain4j:langchain4j-community-zhipu-ai:1.25.0-beta35")

    testImplementation("junit:junit:4.13.2")
}
