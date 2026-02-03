import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

// ══════════════════════════════════════════════════════════════════════════════
// Load B2C secrets from local.properties (excluded from git)
// ══════════════════════════════════════════════════════════════════════════════
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

// Helper to get property with default
fun getLocalProperty(key: String, default: String = ""): String =
    localProperties.getProperty(key, default)

android {
    namespace = "org.cloud.anonymous.androidb2clogin"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.cloud.anonymous.androidb2clogin"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.1.0"

        // Use HiltTestRunner for @HiltAndroidTest support
        testInstrumentationRunner = "org.cloud.anonymous.androidb2clogin.HiltTestRunner"
        
        // ══════════════════════════════════════════════════════════════════════
        // B2C Configuration → BuildConfig fields
        // ══════════════════════════════════════════════════════════════════════
        buildConfigField("String", "B2C_TENANT_NAME", 
            "\"${getLocalProperty("B2C_TENANT_NAME")}\"")
        buildConfigField("String", "B2C_TENANT_ID", 
            "\"${getLocalProperty("B2C_TENANT_ID")}\"")
        buildConfigField("String", "B2C_CLIENT_ID", 
            "\"${getLocalProperty("B2C_CLIENT_ID")}\"")
        buildConfigField("String", "B2C_SIGN_IN_POLICY", 
            "\"${getLocalProperty("B2C_SIGN_IN_POLICY")}\"")
        buildConfigField("String", "B2C_PASSWORD_RESET_POLICY", 
            "\"${getLocalProperty("B2C_PASSWORD_RESET_POLICY")}\"")
        
        // Construct full redirect URI
        val redirectScheme = getLocalProperty("B2C_REDIRECT_SCHEME", "msauth")
        val redirectHost = getLocalProperty("B2C_REDIRECT_HOST")
        val redirectPath = getLocalProperty("B2C_REDIRECT_PATH")
        buildConfigField("String", "B2C_REDIRECT_URI", 
            "\"$redirectScheme://$redirectHost$redirectPath\"")
        
        // Manifest placeholders for deep link intent-filter
        manifestPlaceholders["b2cRedirectScheme"] = redirectScheme
        manifestPlaceholders["b2cRedirectHost"] = redirectHost
        manifestPlaceholders["b2cRedirectPath"] = redirectPath
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        jvmToolchain(17)
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    
    // Enable default values for Android classes in unit tests
    // This allows android.util.Base64 to work in JVM tests
    @Suppress("UnstableApiUsage")
    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    
    // Networking (B2C Token Exchange) - kotlinx.serialization for performance
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    
    // DataStore (Secure Token Storage with Keystore encryption)
    implementation(libs.datastore.preferences)
    
    // Coroutines
    implementation(libs.coroutines.android)
    
    // Lifecycle (ViewModel + StateFlow)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime)
    
    // Navigation
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    
    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    
    // Testing - JUnit 6 (Jupiter)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    
    // Hilt Testing
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
    
    // Android Instrumented Tests
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

// Configure JUnit Platform for all test tasks
tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}