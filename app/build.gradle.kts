import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 고정 서명 키 설정.
// 우선순위: 환경변수(SIGNING_*) > 루트의 keystore.properties(둘 다 gitignore 대상).
// 값이 모두 준비된 경우에만 고정 서명을 쓰고, 없으면 기본 debug 서명으로 빌드한다.
val keystoreProperties = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.exists()) {
        FileInputStream(propsFile).use { load(it) }
    }
}

fun signingValue(envName: String, propName: String): String? =
    System.getenv(envName)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(propName)?.takeIf { it.isNotBlank() }

val fixedStoreFile = signingValue("SIGNING_STORE_FILE", "storeFile")
val fixedStorePassword = signingValue("SIGNING_STORE_PASSWORD", "storePassword")
val fixedKeyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
val fixedKeyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")

val hasFixedSigning = !fixedStoreFile.isNullOrBlank() &&
    !fixedStorePassword.isNullOrBlank() &&
    !fixedKeyAlias.isNullOrBlank() &&
    !fixedKeyPassword.isNullOrBlank() &&
    rootProject.file(fixedStoreFile).exists()

android {
    namespace = "com.studyguard.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.studyguard.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.1.1"
    }

    signingConfigs {
        if (hasFixedSigning) {
            create("fixed") {
                storeFile = rootProject.file(fixedStoreFile!!)
                storePassword = fixedStorePassword!!
                keyAlias = fixedKeyAlias!!
                keyPassword = fixedKeyPassword!!
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasFixedSigning) {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
        release {
            isMinifyEnabled = false
            if (hasFixedSigning) {
                signingConfig = signingConfigs.getByName("fixed")
            }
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

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
}
