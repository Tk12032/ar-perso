plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

/** Le code du jeu, tel quel. Les fichiers exclus n'existent qu'en version Android ; `native/` a leur équivalent. */
val game = "../app/src/main/java"
val androidOnly = listOf("MainActivity.kt", "ZoneMap.kt", "FootageCamera.kt")

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Game"
            isStatic = true
            binaryOption("bundleId", "be.leomangez.foundfootage.game")
        }
    }
    jvm("preview") // aperçu et vérification sans Mac

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.material3:material3:1.13.0")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        }
        iosMain { kotlin.srcDirs(game, "compat", "compat-native", "native") }
        iosTest {
            kotlin.srcDirs("../app/src/test/java", "test-native")
            dependencies { implementation(kotlin("test")) }
        }
        getByName("previewMain") {
            kotlin.srcDirs(game, "compat", "preview")
            dependencies { implementation(compose.desktop.currentOs) }
        }
        // Les robots jouent des centaines d'enquêtes : déjà fait à chaque compilation Android.
        iosTest { kotlin.exclude("**/Bot*.kt") }
        iosMain { kotlin.exclude(androidOnly.map { "**/arperso/$it" }) }
        getByName("previewMain") { kotlin.exclude(androidOnly.map { "**/arperso/$it" }) }
    }
}

tasks.register<JavaExec>("preview") {
    val main = kotlin.targets.getByName("preview").compilations.getByName("main")
    classpath(main.output.allOutputs, main.runtimeDependencyFiles)
    mainClass = "PreviewKt"
    args(layout.buildDirectory.dir("preview").get().asFile.path)
}
