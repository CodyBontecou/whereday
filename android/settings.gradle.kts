// Each group is looked up only where it lives. Unfiltered, Gradle asked Google for plugins it doesn't
// host (KSP, test-retry) before the right repository, and an error or timeout there (not a clean 404)
// failed CI with "Plugin [id: 'com.google.devtools.ksp' ...] was not found" (3 of 60 android-tests runs).
pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter {
                includeGroup("org.gradle.test-retry") // plugin marker
                includeModule("org.gradle", "test-retry-gradle-plugin")
            }
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
                excludeGroupByRegex("com\\.google\\.devtools\\.ksp.*") // KSP is on Maven Central
            }
        }
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
                excludeGroupByRegex("com\\.google\\.devtools\\.ksp.*") // KSP is on Maven Central
            }
        }
        mavenCentral()
        // ScrawlKit for debug builds, published to ~/.m2 from ~/dev/scrawl/android.
        mavenLocal { content { includeGroup("dev.kitlangton.scrawl") } }
    }
}
rootProject.name = "Whereday"
include(":automation-client", ":app", ":domain", ":data", ":platform", ":export", ":geography", ":geography-assets", ":billing")
