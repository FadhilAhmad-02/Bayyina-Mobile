plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val mockitoAgent = configurations.create("mockitoAgent")
android {
    namespace = "id.ac.unimal.bayyina"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.ac.unimal.bayyina"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.5.0"
        manifestPlaceholders["appLabel"] = "Bayyina"
    }
    buildFeatures { buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { testTask ->
            testTask.jvmArgumentProviders.add(org.gradle.process.CommandLineArgumentProvider {
                listOf("-javaagent:${mockitoAgent.asPath}")
            })
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildTypes {
        release { isMinifyEnabled = false }
        create("audioPreview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".preview15"
            versionNameSuffix = "-uji-audio"
            manifestPlaceholders["appLabel"] = "Bayyina 1.5"
            matchingFallbacks += "debug"
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.15.2")
    mockitoAgent("org.mockito:mockito-core:5.15.2") { isTransitive = false }
    testImplementation("org.robolectric:robolectric:4.14.1")
}
