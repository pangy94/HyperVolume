plugins {
    id("com.android.application")
}

android {
    namespace = "com.hypervolume"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.hypervolume"
        minSdk = 31
        targetSdk = 37
        versionCode = 72
        versionName = "3.2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/*.kotlin_module",
            "META-INF/*.version",
            "META-INF/LICENSE*",
        )
    }

    lint {
        abortOnError = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.dir",
                layout.buildDirectory.dir("robolectric-deps").get().asFile.absolutePath)
            it.systemProperty("robolectric.dependency.repo.url",
                "https://repo1.maven.org/maven2")
            it.systemProperty("maven.repo.local",
                layout.buildDirectory.dir("m2").get().asFile.absolutePath)
            it.maxHeapSize = "2g"
        }
    }
}

dependencies {
    // Provided by the Xposed framework at runtime; must never be bundled.
    compileOnly("io.github.libxposed:api:102.0.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}
