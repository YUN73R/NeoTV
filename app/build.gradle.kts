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

// 使用独立构建目录，避免旧 build 产物被占用时无法清理
layout.buildDirectory = file("build2")

android {
    namespace = "com.neotv.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.neotv.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    // 正式版签名（个人自用项目，密钥随仓库保存；发布时请勿外传 keystore）
    signingConfigs {
        create("release") {
            storeFile = file("neotv-release.jks")
            storePassword = "neotv2026"
            keyAlias = "neotv"
            keyPassword = "neotv2026"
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
