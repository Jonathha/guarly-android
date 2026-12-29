pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "FF Game Optimizer"

include(":app")
// Cloud projects come from the explicit build registry, not arbitrary repo folders.
val cloudRegistry = groovy.json.JsonSlurper().parse(file("cloud/modules.json")) as Map<*, *>
val modules = cloudRegistry["modules"] as List<*>
val cloudProjects = modules.map { module ->
  val task = (module as Map<*, *>)["task"] as String
  val match = Regex("^:(cloud-[a-z0-9-]+):assembleCloud[A-Za-z0-9]+Release$").matchEntire(task)
  requireNotNull(match) { "Invalid cloud module task: $task" }.groupValues[1]
}.toSet()
cloudProjects.forEach { name ->
  require(file("$name/build.gradle.kts").isFile) { "Cloud project $name not found" }
  include(":$name")
}
