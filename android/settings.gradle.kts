pluginManagement {
    repositories {
        val mirror = System.getenv("FLASHCARD_MAVEN_MIRROR")
        if (mirror.isNullOrBlank()) {
            google()
            mavenCentral()
            gradlePluginPortal()
        } else {
            maven { url = uri("$mirror/google") }
            maven { url = uri("$mirror/central") }
            maven { url = uri("$mirror/plugins") }
        }
    }
    resolutionStrategy {
        eachPlugin {
            when (requested.id.id) {
                "com.android.application", "com.android.kotlin.multiplatform.library" -> useModule("com.android.tools.build:gradle:${requested.version}")
                "org.jetbrains.kotlin.multiplatform" -> useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:${requested.version}")
                "org.jetbrains.kotlin.plugin.compose" -> useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
                "org.jetbrains.kotlin.plugin.serialization" -> useModule("org.jetbrains.kotlin:kotlin-serialization:${requested.version}")
            }
        }
    }
}
rootProject.name = "FlashCardProMax"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
dependencyResolutionManagement {
    repositories {
        maven { url = uri("${rootDir}/shared/libs/maven"); content { includeGroup("rustls") } }
        val mirror = System.getenv("FLASHCARD_MAVEN_MIRROR")
        if (mirror.isNullOrBlank()) {
            google()
            mavenCentral()
        } else {
            maven { url = uri("$mirror/google") }
            maven { url = uri("$mirror/central") }
        }
    }
}
include(":androidApp", ":shared")
