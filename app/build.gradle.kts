plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 发版签名（P9）：密钥与口令不进仓库，构建时用环境变量或 -P 属性注入：
//   FC_KEYSTORE_FILE / FC_KEYSTORE_PASSWORD / FC_KEY_ALIAS / FC_KEY_PASSWORD
// 未提供时 release 回退用 debug 签名（仅供本地验证构建，不用于分发）。
val releaseStoreFile: String? = System.getenv("FC_KEYSTORE_FILE")
    ?: (project.findProperty("fc.keystore.file") as String?)
val releaseStorePassword: String? = System.getenv("FC_KEYSTORE_PASSWORD")
    ?: (project.findProperty("fc.keystore.password") as String?)
val releaseKeyAlias: String = System.getenv("FC_KEY_ALIAS")
    ?: (project.findProperty("fc.key.alias") as String?) ?: "focuscharge"
val releaseKeyPassword: String? = System.getenv("FC_KEY_PASSWORD")
    ?: (project.findProperty("fc.key.password") as String?)
val hasReleaseKey = releaseStoreFile != null && releaseStorePassword != null &&
    releaseKeyPassword != null && rootProject.file(releaseStoreFile).exists()

android {
    namespace = "com.myhome.focuscharge"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.myhome.focuscharge"
        minSdk = 26
        targetSdk = 34
        // 版本号唯一来源：tools/sync_version.py 从这里同步 app_config.json.app_version
        versionCode = 10
        versionName = "1.1.8"
        vectorDrawables { useSupportLibrary = true }
        // 真机 arm64 + MuMu 模拟器 x86_64
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // P9：R8 压缩混淆 + 资源收缩；assets 下的配置/题库/图标全部保留（见 proguard-rules.pro）
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.02.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
