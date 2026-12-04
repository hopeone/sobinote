import java.util.Properties

plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// 프로젝트 최상위의 UTF-8 설정을 읽어 키스토어 경로에 한글을 사용할 수 있게 한다.
val localSigningFile = rootProject.file("keystore.properties")
val localSigningProperties = Properties().apply {
    if (localSigningFile.isFile) {
        localSigningFile.reader(Charsets.UTF_8).use { load(it) }
    }
}
val localSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .map { localSigningProperties.getProperty(it) }
val useLocalSigning = localSigning.all { !it.isNullOrEmpty() }

// 로컬 항목이 모두 채워지기 전까지 기존 배포용 환경변수 방식을 유지한다.
val fieldSigningVariables = listOf(
    "OLLIBUDGET_EXISTING_STORE", "OLLIBUDGET_EXISTING_STORE_PASSWORD",
    "OLLIBUDGET_EXISTING_ALIAS", "OLLIBUDGET_EXISTING_KEY_PASSWORD"
)
val fieldSigning = if (useLocalSigning) localSigning else {
    fieldSigningVariables.map { providers.environmentVariable(it).orNull }
}
val useExistingSigning = fieldSigning.any { it != null }
check(!useExistingSigning || fieldSigning.all { !it.isNullOrEmpty() }) {
    "기존 서명 설정의 환경변수 네 가지를 모두 지정해 주세요."
}

android {
    namespace = "com.hopeone.ollibudget"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.hopeone.ollibudget"
        minSdk = 26
        targetSdk = 37
        // 기존 배포본에서 업데이트할 수 있도록 버전 코드는 배포할 때마다 높인다.
        versionCode = 5
        versionName = "1.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (useExistingSigning) create("existingInstall") {
            // 로컬 설정의 상대 경로는 프로젝트 최상위 기준으로 해석한다.
            val signingPath = checkNotNull(fieldSigning[0])
            storeFile = if (useLocalSigning) rootProject.file(signingPath) else file(signingPath)
            storePassword = fieldSigning[1]
            keyAlias = fieldSigning[2]
            keyPassword = fieldSigning[3]
        }
    }

    buildTypes {
        release {
            if (useExistingSigning) signingConfig = signingConfigs.getByName("existingInstall")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.google.play.services.auth)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// 연결된 서명이 있으면 기존 설치용 APK를, 없으면 개발 검증용 디버그 APK를 만든다.
tasks.register<Copy>("packageFieldTestApk") {
    val variant = if (useExistingSigning) "release" else "debug"
    dependsOn(if (useExistingSigning) "assembleRelease" else "assembleDebug")
    from(layout.buildDirectory.file("outputs/apk/$variant/app-$variant.apk"))
    into(rootProject.layout.buildDirectory.dir("field-test"))
    rename { "olli_budget.apk" }
}
