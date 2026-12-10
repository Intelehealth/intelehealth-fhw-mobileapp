// Intelehealth CMS SDK: its own Gradle build, included by the FHW app through
// includeBuild("cms-sdk"). It must never depend on the app's modules, so it can
// move to its own repository later without changes.
pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "cms-sdk"

include(":cms-bom")
include(":cms-core")

// Feature modules: one per IntegratorAPI domain
include(":cms-auth")
include(":cms-directory")
include(":cms-policy")
include(":cms-consent")
include(":cms-evidence")
include(":cms-rights")
include(":cms-grievance")
include(":cms-notifications")
include(":cms-wallet")
// newModule: feature modules go above this line

// Country rules
include(":cms-jurisdiction-api")
include(":cms-jurisdiction-in-dpdp")
include(":cms-country-in")

// Optional extras
include(":cms-ui")
include(":cms-java")
include(":cms-testing")
include(":sample-app")

// Konsist tests that enforce the module rules
include(":architecture-tests")
