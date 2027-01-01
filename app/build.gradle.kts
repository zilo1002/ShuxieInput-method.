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
        versionCode = 11
        versionName = "0.1.1.9"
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
    testImplementation("junit:junit:4.13.2")
}
