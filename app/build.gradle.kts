import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

kapt {
    arguments {
        arg("AROUTER_MODULE_NAME", project.name)
    }
}

android {
    namespace = "com.ainux"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ainux"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // The bundled proot binaries (in :linux) are arm64-v8a only, so the whole app is
        // built for that ABI.
        ndk { abiFilters += "arm64-v8a" }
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

    // Layered library modules: everything under com.ainux except UI/usb lives here.
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(project(":terminal"))
    implementation(project(":linux"))
    implementation(project(":ai"))
    implementation(project(":mcp"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation("com.alibaba:arouter-api:1.5.2")
    kapt("com.alibaba:arouter-compiler:1.5.2")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("com.github.mik3y:usb-serial-for-android:3.12.0")

    testImplementation("junit:junit:4.13.2")
}
