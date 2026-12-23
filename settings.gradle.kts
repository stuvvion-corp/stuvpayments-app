rootProject.name = "stuvpayments-app"

pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }

// Android, iOS y web se añaden como destinos nuevos de sharedLogic y sharedUI: el código común ya no depende del escritorio.
include(":desktopApp")
include(":sharedLogic")
include(":sharedUI")
