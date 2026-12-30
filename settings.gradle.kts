dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://maven.mozilla.org/maven2") {
            content { includeGroup("org.mozilla.geckoview") }
        }
    }
}

rootProject.name = "ink"
include(":ink-ui")
include(":ink-phone")
include(":ink-messages")
include(":ink-clock")
include(":ink-calculator")
include(":ink-launcher")
include(":ink-weather")
include(":ink-gallery")
include(":ink-tasks")
include(":ink-calendar")
include(":ink-notes")
include(":ink-music")
include(":ink-chats")
include(":ink-chats:tdlib")
include(":ink-browser")
