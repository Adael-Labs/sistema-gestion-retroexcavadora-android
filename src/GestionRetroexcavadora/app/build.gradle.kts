plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}


android {
    namespace = "cl.retroexcavadora.gestion"
    compileSdk = 36

    defaultConfig {
        applicationId = "cl.retroexcavadora.gestion"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "2.0-offline"
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")

    // Room (100% local / offline)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
}
