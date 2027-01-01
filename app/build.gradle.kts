import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "in.codersnextdoor.drugsafe"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "in.codersnextdoor.drugsafe"
        minSdk = 26
        targetSdk = 37
        versionCode = 70
        versionName = "7.0"
        buildConfigField("String", "START", "\"${providers.gradleProperty("start").orNull ?: "old"}\"") // which way to start is being measured, see proof/start.sh
        ndk { abiFilters += (providers.gradleProperty("abi").orNull ?: "arm64-v8a,armeabi-v7a").split(",") }
    }
    buildTypes {
        release { // small and fast; signed with the test key until the project has its own store key
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("roborazzi.test.record", "true"); it.systemProperty("robolectric.graphicsMode", "NATIVE"); it.maxHeapSize = "3g" } } }
    androidResources { noCompress += "onnx" }
    packaging { jniLibs.useLegacyPackaging = true // the reading library is stored packed
        resources.excludes += setOf("META-INF/versions/**", "META-INF/*.md", "org/bouncycastle/pqc/**", "org/bouncycastle/x509/**") }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
dependencies {
    constraints { implementation("com.google.guava:guava:33.7.2-android") { because("GHSA-xxph-c9ww-hj94: the version the camera library asks for has a known hole") } }
    implementation(project(":reader"))
    implementation(project(":brain"))
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    implementation("io.github.zxing-cpp:android:3.2.3") // QR, DataMatrix, bar codes; Apache 2.0
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    for (part in listOf("core", "camera2", "lifecycle", "view")) implementation("androidx.camera:camera-$part:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4"); debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2") // pictures of every screen, drawn without a phone
    testImplementation("org.robolectric:robolectric:4.18.1")
    for (part in listOf("roborazzi", "roborazzi-compose")) testImplementation("io.github.takahirom.roborazzi:$part:1.85.0")
}
