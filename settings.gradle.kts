rootProject.name = "stuvpayments-app"

pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }

include(":androidApp")
include(":desktopApp")
include(":webApp")
include(":sharedLogic")
include(":sharedUI")
