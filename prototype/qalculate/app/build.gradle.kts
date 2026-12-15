plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// KalC's own parser and number types, so that the prototype takes KalC's notation. They are copied
// because KalC's source folder also holds its screens, which do not belong here.
val kalcSources = layout.buildDirectory.dir("kalc-sources")
val copyKalc by tasks.registering(Sync::class) {
    val classes = listOf(
        "CalcException", "Num", "Matrix", "Node", "Parser", "Formula", "Engine", "Quadrature",
        "Rational", "Symbolic", "Integrator",
    )
    from("../../../src") {
        include(classes.map { "com/flickcalc/app/$it.java" })
    }
    into(kalcSources)
}
tasks.named("preBuild") { dependsOn(copyKalc) }

android {
    sourceSets.getByName("main").java.srcDir(kalcSources.get().asFile)
    namespace = "com.flickcalc.qprototype"
    compileSdk = 35

    defaultConfig {
        // Not KalC's package name, so the prototype installs beside it.
        applicationId = "com.flickcalc.qprototype"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    // One APK per processor type. libkalcq.so comes from native/build.sh.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // A test key: this is a prototype, not something to publish.
            signingConfig = signingConfigs.getByName("debug")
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
