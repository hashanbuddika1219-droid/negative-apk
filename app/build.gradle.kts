plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.example.negative"
    compileSdk = 34
    defaultConfig {
        applicationId = "lk.hashan.productionsheet"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.webkit:webkit:1.11.0")
}
val copyHtml = tasks.register<Copy>("copyHtml") {
    from(rootProject.file("index.html"))
    into(layout.projectDirectory.dir("src/main/assets"))
}
val copyIcon = tasks.register<Copy>("copyIcon") {
    from(rootProject.file("icon.png"))
    into(layout.projectDirectory.dir("src/main/res/drawable-nodpi"))
    rename { "app_icon.png" }
}
tasks.named("preBuild") { dependsOn(copyHtml, copyIcon) }
