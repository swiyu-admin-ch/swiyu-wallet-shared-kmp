import project.convention.logic.version

plugins {
    alias(libs.plugins.swiyu.kmp.library)
    alias(libs.plugins.swiyu.kmp.maven.publish)
    alias(libs.plugins.swiyu.kmp.module.version)
    alias(libs.plugins.swiyu.kmp.jna.native.fix)
}

moduleVersion {
    moduleVersion.set(version("consistency"))
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":dcql"))
            implementation(libs.kapun.dcql.sdjwt)
            implementation(libs.kapun.crypto)
            implementation(libs.kapun.util)
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
