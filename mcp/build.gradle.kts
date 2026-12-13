plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ainux.mcp"
    compileSdk = 35

    defaultConfig {
        minSdk = 29

        // Library modules cannot see the app's BuildConfig; the version reported by the
        // MCP server is owned here.
        buildConfigField("String", "VERSION_NAME", "\"1.0.0\"")
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    api(project(":data"))
    // AinuxTools wraps LinuxManager for the MCP tool surface.
    api(project(":linux"))

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // MCP server: official modelcontextprotocol/kotlin-sdk served over Ktor CIO.
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.9.0")
    implementation("io.ktor:ktor-server-cio:3.2.3")

    // Tool specifications are declared as langchain4j ToolSpecification / JsonObjectSchema
    // objects; :ai holds the rest of langchain4j.
    implementation("dev.langchain4j:langchain4j-core:1.25.0")
}
