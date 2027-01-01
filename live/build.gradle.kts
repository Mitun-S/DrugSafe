plugins { kotlin("multiplatform") version "2.5.0" }
repositories { mavenCentral() }
kotlin {
    js { // the app's own reading and deciding code, as a module for the page
        outputModuleName = "drugsafe"
        useEsModules()
        nodejs()
        binaries.library()
        compilerOptions { target = "es2015" }
    }
    sourceSets {
        jsMain {
            kotlin.srcDirs("src", "../brain/src/main/kotlin", "../reader/src/main/kotlin")
            // Only what needs the phone stays out: see Platform.kt in src for the page's own part.
            kotlin.exclude { it.file.path.replace('\\', '/').let { p -> "/src/main/kotlin/" in p && p.substringAfterLast('/') in setOf("Platform.kt", "Reader.kt", "Relay.kt", "Vault.kt") } }
            dependencies { implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0"); implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2") }
        }
    }
}
