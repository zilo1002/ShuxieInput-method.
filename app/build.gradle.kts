import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 内置字体子集在仓库以 base64 文本存（src/main/font/），构建时解码为 asset。
val decodeBundledFont by tasks.registering {
    val source = layout.projectDirectory.file("src/main/font/shuxie-sans.otf.b64")
    val outputDir = layout.buildDirectory.dir("generated/shuxie-assets")
    inputs.file(source)
    outputs.dir(outputDir)
    doLast {
        val out = outputDir.get().asFile
        out.mkdirs()
        val decoded = Base64.getMimeDecoder()
            .decode(source.asFile.readText())
        out.resolve("shuxie-sans.otf").writeBytes(decoded)
    }
}

android {
    namespace = "com.zilo1002.shuxie"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zilo1002.shuxie"
        minSdk = 35
        targetSdk = 35
        versionCode = 25
        versionName = "0.1.3.3"
        // ML Kit 翻译原生库按 ABI 打包：只留真机 arm 两种 ABI（x86 模拟器不打包），
        // 避免四 ABI 全量把 APK 撑到 77MB。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    packaging {
        jniLibs {
            // 原生库压缩进 APK、安装时解压：APK 体积近半，运行走解压后的库文件。
            useLegacyPackaging = true
        }
    }

    sourceSets {
        getByName("main") {
            assets.srcDirs(
                "src/main/assets",
                layout.buildDirectory.dir("generated/shuxie-assets")
            )
        }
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
    kotlinOptions {
        jvmTarget = "17"
    }
}

tasks.named("preBuild") {
    dependsOn(decodeBundledFont)
}

dependencies {
    implementation("com.google.mlkit:translate:17.0.3")
    testImplementation("junit:junit:4.13.2")
}
