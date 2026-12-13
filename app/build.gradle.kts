import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
    id("com.google.devtools.ksp")
}

kapt {
    arguments {
        arg("AROUTER_MODULE_NAME", project.name)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

android {
    namespace = "com.ainux"
    compileSdk = 35
    // The bundled proot binaries are arm64-v8a only, so the whole app is built for that ABI.
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.ainux"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        ndk { abiFilters += "arm64-v8a" }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }

    // Release signing is read from keystore.properties or environment variables. The repository
    // ships a public test keystore only; without a storeFile the release APK stays unsigned.
    signingConfigs {
        create("release") {
            val props = Properties()
            val propsFile = rootProject.file("keystore.properties")
            if (propsFile.exists()) propsFile.inputStream().use { props.load(it) }
            val store = props.getProperty("storeFile") ?: System.getenv("AINUX_KEYSTORE")
            if (store != null) {
                storeFile = rootProject.file(store)
                storePassword = props.getProperty("storePassword") ?: System.getenv("AINUX_STORE_PASSWORD")
                keyAlias = props.getProperty("keyAlias") ?: System.getenv("AINUX_KEY_ALIAS")
                keyPassword = props.getProperty("keyPassword") ?: System.getenv("AINUX_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) signingConfig = releaseSigning
        }
    }
    buildFeatures { viewBinding = true; buildConfig = true }
    packaging {
        jniLibs {
            // proot, its loader and its dependencies are executed as host processes, so they must
            // be extracted to nativeLibraryDir at install time (Android 10+ W^X). The prebuilt
            // ELF files are already stripped; do not let AGP rewrite them.
            useLegacyPackaging = true
            keepDebugSymbols += setOf(
                "**/libproot.so",
                "**/libprootloader.so",
                "**/libtalloc.so",
                "**/libandroid-shmem.so"
            )
        }
        resources.excludes += setOf(
            "META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
            "META-INF/INDEX.LIST", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
            "META-INF/io.netty.versions.properties", "META-INF/*.properties"
        )
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")

    implementation("com.alibaba:arouter-api:1.5.2")
    kapt("com.alibaba:arouter-compiler:1.5.2")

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

    // rootfs / .deb extraction without relying on a host tar binary
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")

    implementation("com.github.mik3y:usb-serial-for-android:3.12.0")

    testImplementation("junit:junit:4.13.2")

    // MCP server: official modelcontextprotocol/kotlin-sdk served over Ktor CIO.
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.9.0")
    implementation("io.ktor:ktor-server-cio:3.2.3")
}
