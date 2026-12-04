// SmartTube Flow Theater: Quest-only immersive shell (separate build, newer toolchain)
pluginManagement {
  repositories {
    mavenCentral()
    google()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    mavenCentral()
    google()
  }
}

rootProject.name = "SmartTubeFlowTheater"

include(":app")
