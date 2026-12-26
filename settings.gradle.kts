rootProject.name = "stuvpayments-app"

pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }

// iOS y web se añaden como destinos nuevos de sharedLogic y sharedUI: el código común no depende de la plataforma.
include(":androidApp")
include(":desktopApp")
include(":sharedLogic")
include(":sharedUI")
