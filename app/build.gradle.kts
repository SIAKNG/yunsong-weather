plugins {
    alias(libs.plugins.android.application)
}

// Optional local-only artwork. Original third-party SVGs are not part of this repository.
val privateIconAssetsDir = providers.gradleProperty("privateIconAssetsDir").orNull
require(providers.gradleProperty("localOriginalWeatherBuild").orNull != "true" || privateIconAssetsDir != null) {
    "The original-artwork device build requires privateIconAssetsDir"
}


// Public repository: only the user-configured edition; never read personal credentials.
android {
    namespace = "com.example.weatherapp"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "com.example.weatherapp"
        minSdk = 24
        targetSdk = 37
        versionCode = 16
        versionName = "1.7"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "USER_CONFIGURABLE", "true")
        buildConfigField("boolean", "HAS_PRIVATE_ICON_ASSETS", (privateIconAssetsDir != null).toString())
        listOf("WEATHER_GATEWAY_BASE_URL", "CAIYUN_EMBEDDED_TOKEN", "LEGACY_QWEATHER_HOST",
            "LEGACY_QWEATHER_KID", "LEGACY_QWEATHER_SUB", "LEGACY_QWEATHER_PRIVATE_KEY_PEM").forEach {
            buildConfigField("String", it, "\"\"")
        }
    }
    flavorDimensions += "credentials"
    productFlavors {
        create("userApi") {
            dimension = "credentials"
            applicationIdSuffix = ".userapi"
            versionNameSuffix = "-userapi"
        }
    }
    buildFeatures { buildConfig = true }
    if (privateIconAssetsDir != null) {
        val privateAssets = rootProject.file(privateIconAssetsDir)
        require(privateAssets.isDirectory) { "privateIconAssetsDir must point to an existing assets directory" }
        val requiredWeatherIcons = """
            tq-1 yewan duoyun yejianduoyun yin mai xiaoyu zhongyu dayu baoyu leizhenyu wu
            xiaoxue zhongxue daxue baoxue yujiaxue fuchen yangsha dafeng richu riluo
        """.trimIndent().split(Regex("\\s+"))
        val missingIcons = requiredWeatherIcons.filterNot { privateAssets.resolve("weather/$it.svg").isFile }
        require(missingIcons.isEmpty()) { "The original weather artwork is incomplete: $missingIcons" }
        sourceSets.getByName("main").assets.srcDir(privateAssets)
    }
    buildTypes {
        release {
            // Intentionally unsigned. Keep signing material outside Git and sign locally.
            optimization { enable = false }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // Public Maven artifact, compile-only; ColorOS supplies its runtime implementation.
    compileOnly("com.oplus.animation:viewseamless:1.0.0@aar")
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.androidsvg)
    implementation(libs.androidx.viewpager2)
    implementation(libs.swiperefreshlayout)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.eddsa)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
