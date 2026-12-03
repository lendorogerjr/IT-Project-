plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinxSerialization) apply false
}

// De Bureau-map staat in iCloud: die maakt kopieën "bestand 2" in build-mappen en breekt de build.
// Mappen die op ".nosync" eindigen worden door iCloud overgeslagen.
allprojects {
    layout.buildDirectory.set(rootProject.file("build.nosync/${project.name}"))
}
