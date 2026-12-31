// :app —— 桌面的全部实现（单 module）。
//
// SDK 线：minSdk 23（老盒子仍能用）/ targetSdk 34 / compileSdk 36（本机只装了 android-36）。
// targetSdk 不用 36：从 23 → 34 的行为变更我们已经能覆盖，再往上跳到一个没验证过的
// 平台上只会多出不可控的窗口/权限行为，与「先把桌面跑起来」冲突。
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// release 签名的口径：keystore 本体在仓库外，密码与别名在仓库根的
// keystore.properties（gitignored）里。文件不存在就「不配签名」——
// 这样新克隆的机器和 CI 上 assembleRelease 仍然能跑通，只是产出未签名包，
// 而不会在配置阶段直接失败。
// 注意必须 import：脚本作用域里的 `java` 是 JavaPluginExtension，不是包名。
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseSigning = !keystoreProps.getProperty("storeFile").isNullOrBlank()

android {
    namespace = "com.tiantian.zero2"
    compileSdk = 36

    defaultConfig {
        // 包名用 com.tiantian.zero2 而不是 com.tiantian.zero：同包名不同签名
        // 会让「升级/覆盖安装」直接失败，加后缀才能和另一个包并存。
        applicationId = "com.tiantian.zero2"
        minSdk = 23
        targetSdk = 34
        versionCode = 11
        versionName = "0.1.10"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.kotlin_module")
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    // ComponentActivity + setContent（桌面壳层，不需要 AppCompat）
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")

    // 只跑 JVM 单元测试：验「背景 = 你装了什么」这条语义（色标置换不变性）
    testImplementation("junit:junit:4.13.2")
}
