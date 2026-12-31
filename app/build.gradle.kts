import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// 公開用の署名。鍵とパスワードは人に見せないものなので、ここには書かず keystore.properties から読む（公開準備/手順.md）
val signing = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f ->
    Properties().apply { f.reader().use { load(it) } }
}
android {
    namespace = "jp.eitango"
    compileSdk = 36
    defaultConfig {
        applicationId = "jp.eitango"
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        versionName = "1.8"
    }
    signingConfigs {
        if (signing != null) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        // 鍵がないときは、署名なしで作る
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    testImplementation("junit:junit:4.13.2")
}

// 日本語のフォルダ名だと Windows で単体テストが動かないため、テスト時は英字のビルド先を指定する
// 例: gradlew testDebugUnitTest -PoutDir=C:/tmp/eitango-build
(findProperty("outDir") as String?)?.let { layout.buildDirectory.set(file(it)) }
