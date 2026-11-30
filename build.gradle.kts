plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
}

repositories {
    mavenCentral()
}

kotlin {
    js {
        browser {
            testTask {
                enabled = false
            }
        }
        nodejs {
            testTask {
                useMocha()
            }
        }
        useEsModules()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        }
        jsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.6.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
        }
        jsTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
