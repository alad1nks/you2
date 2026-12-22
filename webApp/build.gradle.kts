plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val siteKey = providers.environmentVariable("YOU2_RECAPTCHA_SITE_KEY").orElse("")

tasks.withType<ProcessResources>().configureEach {
    val key = siteKey.get()
    inputs.property("recaptchaSiteKey", key)
    filesMatching("index.html") {
        require(key.matches(Regex("[A-Za-z0-9_-]*"))) { "Invalid reCAPTCHA site key" }
        filter { line ->
            line.replace("name=\"you2-recaptcha\" content=\"\"", "name=\"you2-recaptcha\" content=\"$key\"")
        }
    }
}

tasks.register<Sync>("stagePairingWeb") {
    val configured = siteKey.get().isNotBlank()
    dependsOn("jsBrowserDistribution")
    from(layout.buildDirectory.dir("dist/js/productionExecutable")) {
        exclude("**/*.map")
    }
    into(rootProject.layout.projectDirectory.dir("hosting/public/app"))
    doFirst { require(configured) { "Set YOU2_RECAPTCHA_SITE_KEY before staging Web." } }
}

kotlin {
    js {
        browser()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.shared)

            implementation(libs.compose.ui)
        }
    }
}
