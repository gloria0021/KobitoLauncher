plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.aboutlibraries.android)
}

android {
    namespace = "jp.miyavi.android.kobitolauncher"
    compileSdk = 37

    defaultConfig {
        applicationId = "jp.miyavi.android.kobitolauncher"
        minSdk = 33
        targetSdk = 37
        versionCode = 14
        versionName = "1.1.6"
    }

    // ストアに出す版の鍵（アップロード鍵）は ~/.gradle/gradle.properties の KOBITO_* から読む（レポジトリには置かない）
    val uploadStoreFile = providers.gradleProperty("KOBITO_STORE_FILE").orNull
    signingConfigs {
        if (uploadStoreFile != null) create("upload") {
            storeFile = file(uploadStoreFile)
            storePassword = providers.gradleProperty("KOBITO_STORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("KOBITO_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("KOBITO_KEY_PASSWORD").get()
        }
        // 端末を替えても上書きインストールできるよう、共有のデバッグ鍵（app/debug.keystore、git 管理外）で署名する。
        // 鍵が無い環境（clone した直後）は Android 標準のデバッグ鍵のまま
        if (file("debug.keystore").exists()) getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // アップロード鍵があればそれ、無ければ共有のデバッグ鍵で署名する（自分用。scripts/release.sh は鍵が無いと止まる）
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    androidResources {
        // 端末の設定の「アプリの言語」で英語・日本語を選べるようにする
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // 画面を組み立てる試験は 1 本ごとに別の環境を作るので、標準の 512MB では全部を続けて走らせると足りなくなる
            // 別の環境は終わっても片付かず、ヒープの外に溜まる（1 つのプロセスで全部を続けると 9GB を超え、スワップを使い切った。2026-12-24）。
            // 1 クラスごとにプロセスを作り直して空ける（4 クラスごとでは、重い画面の試験が重なって 5.6GB まで増えた）
            all {
                it.maxHeapSize = "3g"
                // 選んで走らせるとき（--tests）は作り直さない（走らせないクラスの分まで作り直して、2 倍以上かかった）
                it.forkEvery = if (gradle.startParameter.taskRequests.any { r -> "--tests" in r.args }) 0 else 1
                // リリースの前に済ませた重い試験だけを除く（scripts/release.sh の --skip）
                (project.findProperty("skipTests") as String?)?.split(',')?.forEach { name -> it.filter.excludeTestsMatching("*.$name") }
            }
        }
    }
}

// オープンソースのライセンスの一覧。ビルドのたびに依存関係から res/raw/aboutlibraries.json を作る（SumahoClaw と同じ）。
// 許諾文はネットから取らない（ランチャーは通信しない。憲章 IV）。アイコンなど依存関係に出ないものは assets/licenses/ から足す
aboutLibraries {
    collect {
        fetchRemoteLicense = false
        fetchRemoteFunding = false
    }
    export {
        excludeFields.addAll("developers", "funding", "scm", "organization")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.text.google.fonts)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.haze.glass)
    implementation(libs.haze.glass.material3)
    implementation(libs.material.kolor)
    implementation(libs.genai.prompt)

    implementation(libs.androidx.window)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    // Baseline Profile を入れる（最初の動きでフレームを落とさない。research R14）
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":benchmark"))

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
}

// 普段使いのホームと保存領域を共有しない実機計測用。プロファイルの生成（nonMinifiedRelease）も同じパッケージで行う
// （普段のランチャーを対象にすると、生成の終わりのアンインストールでホームの配置が消える）。通常のリリースには影響させない。
val measureBuildTypes = listOf("benchmarkRelease", "nonMinifiedRelease")
measureBuildTypes.forEach { type ->
    androidComponents.onVariants(androidComponents.selector().withBuildType(type)) {
        it.applicationId.set("jp.miyavi.android.kobitolauncher.measure")
    }
}
androidComponents.finalizeDsl { dsl ->
    measureBuildTypes.forEach { type ->
        dsl.sourceSets.getByName(type).apply {
            manifest.srcFile("src/benchmarkRelease/AndroidManifest.xml")
            kotlin.directories.add("src/benchmarkRelease/kotlin")
            res.directories.add("src/benchmarkRelease/res")
        }
    }
}
