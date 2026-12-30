import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

// 正式版签名口令：从本机 ~/.gradle/gradle.properties 或环境变量读取，不写入仓库。
// 未配置时不影响 debug 构建，但 assembleRelease 会因空口令失败，避免误发未签名包。
val releaseStorePassword: String? = findProperty("neotv.storePassword") as String?
    ?: System.getenv("NEOTV_STORE_PASSWORD")
val releaseKeyPassword: String? = findProperty("neotv.keyPassword") as String?
    ?: System.getenv("NEOTV_KEY_PASSWORD")

android {
    namespace = "com.neotv.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.neotv.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 4
        versionName = "1.3.0"

        // 仅保留 ARM 架构（arm64-v8a / armeabi-v7a），不打 x86 / x86_64
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("neotv-release.jks")
            storePassword = releaseStorePassword.orEmpty()
            keyAlias = "neotv"
            keyPassword = releaseKeyPassword.orEmpty()
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 产物带版本号，避免与旧文件名冲突（Windows 文件锁 / 多版本共存）
            applicationVariants.all {
                if (buildType.name == "release") {
                    outputs.all {
                        (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                            .outputFileName = "neotv-${versionName}-${versionCode}.apk"
                    }
                }
            }
        }
    }

    // 离线构建时 lint-gradle 依赖可能未缓存，关闭 release 的 lintVital 检查
    lint {
        checkReleaseBuilds = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx")
    implementation("androidx.activity:activity-compose")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.tv:tv-material:1.0.1")

    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.0")
    implementation("androidx.media3:media3-ui:1.9.0")

    // 网络与数据解析
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    // 豆瓣海报异步加载（需带 Referer 请求头）
    implementation("io.coil-kt:coil-compose:2.6.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
