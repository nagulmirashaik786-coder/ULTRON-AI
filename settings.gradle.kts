pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("$rootDir/third_party/ffmpeg-kit-next/prebuilt/bundle-android-aar-24-maven") }
    }
}
rootProject.name = "ULTRON"
include(":app", ":studio-core")
