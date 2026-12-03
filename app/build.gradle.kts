import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseStoreFile = providers.gradleProperty("ANDRI_RELEASE_STORE_FILE").orNull
    ?: providers.environmentVariable("ANDRI_RELEASE_STORE_FILE").orNull
val releaseStorePassword = providers.gradleProperty("ANDRI_RELEASE_STORE_PASSWORD").orNull
    ?: providers.environmentVariable("ANDRI_RELEASE_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.gradleProperty("ANDRI_RELEASE_KEY_ALIAS").orNull
    ?: providers.environmentVariable("ANDRI_RELEASE_KEY_ALIAS").orNull
val releaseKeyPassword = providers.gradleProperty("ANDRI_RELEASE_KEY_PASSWORD").orNull
    ?: providers.environmentVariable("ANDRI_RELEASE_KEY_PASSWORD").orNull
val releaseSigningValues = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
)
val hasAnyReleaseSigningValue = releaseSigningValues.any { !it.isNullOrBlank() }
val hasCompleteReleaseSigning = releaseSigningValues.all { !it.isNullOrBlank() }
val authBaseUrl = providers.gradleProperty("ANDRI_AUTH_BASE_URL").orNull
    ?: providers.environmentVariable("ANDRI_AUTH_BASE_URL").orNull
    ?: "https://113.142.217.35:654"
val escapedAuthBaseUrl = authBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val parsedAuthBaseUrl = runCatching { URI(authBaseUrl) }.getOrNull()
val authBaseUrlIsValid = parsedAuthBaseUrl?.let {
    it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null &&
        it.query == null && it.fragment == null
} == true
if (authBaseUrl.isNotBlank() && !authBaseUrlIsValid) {
    throw GradleException("ANDRI_AUTH_BASE_URL must be a valid HTTPS URL without credentials, query, or fragment.")
}
val verifyReleaseAuthEndpoint = tasks.register("verifyReleaseAuthEndpoint") {
    doLast {
        if (!authBaseUrlIsValid) {
            throw GradleException("Set ANDRI_AUTH_BASE_URL to the production HTTPS login endpoint before building a release.")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(verifyReleaseAuthEndpoint)
}
if (hasAnyReleaseSigningValue && !hasCompleteReleaseSigning) {
    throw GradleException("Release signing is partially configured. Set all ANDRI_RELEASE_* values or leave them all unset.")
}

android {
    namespace = "com.codexserver.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.codexserver.mobile"
        minSdk = 26
        targetSdk = 34
        versionCode = 126
        versionName = "0.1.125"
        buildConfigField("String", "AUTH_BASE_URL", "\"$escapedAuthBaseUrl\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    if (hasCompleteReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = file(requireNotNull(releaseStoreFile))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        getByName("release") {
            if (hasCompleteReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    packaging {
        resources.excludes += "META-INF/versions/**/OSGI-INF/MANIFEST.MF"
        resources.excludes += "META-INF/OSGI-INF/MANIFEST.MF"
        resources.excludes += "META-INF/LICENSE*"
        resources.excludes += "META-INF/NOTICE*"
    }
    sourceSets.getByName("test").java.srcDir("../codex/checks")
}
tasks.withType<Test>().configureEach {
    // Checks resolve project fixtures and temporary files from the repository root.
    workingDir(rootProject.projectDir)
    jvmArgs("-Dfile.encoding=UTF-8")
    maxHeapSize = "256m"
    maxParallelForks = 1
}
tasks.register("exportCheckClasspath") {
    dependsOn("compileDebugUnitTestKotlin", "bundleDebugClassesToRuntimeJar")
    doLast {
        val task = tasks.named<Test>("testDebugUnitTest").get()
        rootProject.file("codex/check-classpath.txt").writeText(task.classpath.asPath)
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("dev.chrisbanes.haze:haze:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.github.mwiede:jsch:0.2.21")
    implementation("org.java-websocket:Java-WebSocket:1.5.7")
    // Android has no Java 15 EdDSA implementation; JSch needs these lightweight crypto primitives.
    implementation("org.bouncycastle:bcprov-jdk18on:1.79")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("io.noties.markwon:core:4.6.2")
    implementation("io.noties.markwon:ext-tables:4.6.2")
    implementation("io.noties.markwon:ext-strikethrough:4.6.2")
    implementation("io.noties.markwon:ext-tasklist:4.6.2")
    implementation("io.noties.markwon:linkify:4.6.2")
    implementation("com.caverock:androidsvg-aar:1.4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
