plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// 기존 설치를 업데이트할 때만 로컬 환경에서 기존 서명 정보를 제공한다.
val fieldSigningVariables = listOf(
    "OLLIBUDGET_EXISTING_STORE", "OLLIBUDGET_EXISTING_STORE_PASSWORD",
    "OLLIBUDGET_EXISTING_ALIAS", "OLLIBUDGET_EXISTING_KEY_PASSWORD"
)
val fieldSigning = fieldSigningVariables.map { providers.environmentVariable(it).orNull }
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
        versionCode = 21
        versionName = "3.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (useExistingSigning) create("existingInstall") {
            storeFile = file(checkNotNull(fieldSigning[0]))
            storePassword = fieldSigning[1]
            keyAlias = fieldSigning[2]
            keyPassword = fieldSigning[3]
        }
    }

    // 촬영 명령에서만 별도 빌드와 테스트 대상을 등록해 일반 Debug와 Release를 유지한다.
    if (providers.gradleProperty("sobinoteDemo").orNull == "true") {
        buildTypes.create("demo") {
            initWith(buildTypes.getByName("debug"))
            applicationIdSuffix = ".demo"
            matchingFallbacks += "debug"
        }
        testBuildType = "demo"
    }

    buildTypes {
        debug {
            // 실사용 앱과 디버그 앱의 설치 및 저장 공간을 분리한다.
            applicationIdSuffix = ".debug"
        }
        release {
            if (useExistingSigning) signingConfig = signingConfigs.getByName("existingInstall")
            optimization {
                // 앱 시작 중 Kotlin 상위 클래스 접근 오류가 발생해 부분 최적화를 해제한다.
                // 다시 켜기 전에는 서명된 릴리즈 APK로 초기화와 홈 진입을 검증한다.
                enable = false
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
