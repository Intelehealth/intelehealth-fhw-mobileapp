plugins {
    `java-platform`
    alias(libs.plugins.cms.publishing)
}

// One version for every SDK artifact. Host apps import it with platform(...).
dependencies {
    constraints {
        api("${project.group}:cms-core:${project.version}")
        api("${project.group}:cms-auth:${project.version}")
        api("${project.group}:cms-directory:${project.version}")
        api("${project.group}:cms-policy:${project.version}")
        api("${project.group}:cms-consent:${project.version}")
        api("${project.group}:cms-evidence:${project.version}")
        api("${project.group}:cms-rights:${project.version}")
        api("${project.group}:cms-grievance:${project.version}")
        api("${project.group}:cms-notifications:${project.version}")
        api("${project.group}:cms-wallet:${project.version}")
        api("${project.group}:cms-jurisdiction-api:${project.version}")
        api("${project.group}:cms-jurisdiction-in-dpdp:${project.version}")
        api("${project.group}:cms-country-in:${project.version}")
        api("${project.group}:cms-ui:${project.version}")
        api("${project.group}:cms-java:${project.version}")
        api("${project.group}:cms-testing:${project.version}")
        // newModule: constraints go above this line
    }
}
