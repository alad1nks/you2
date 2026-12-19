import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.roborazzi)
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    jvm()

    js {
        binaries.executable()
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
    }

    android {
        namespace = "com.alad1nks.you2.shared"
        compileSdk {
            version =
                release(libs.versions.android.compileSdk.get().toInt()) {
                    minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
                }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        getByName("androidHostTest").dependencies {
            implementation(libs.robolectric)
            implementation(libs.compose.ui.test)
        }
        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.firebase.auth)
            implementation(libs.firebase.functions)
            implementation(libs.firebase.firestore)
            implementation(libs.firebase.storage)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.play.services)
            implementation(libs.googleid)
            implementation(projects.core.storage.datastore)
        }
        commonMain.dependencies {
            implementation(libs.compose.ui.backhandler)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(projects.core.data)
            implementation(projects.core.designsystem)
            implementation(projects.core.domain)
            implementation(projects.core.model)
            implementation(projects.core.storage.common)
            implementation(projects.core.ui)
            implementation(projects.feature.auth)
            implementation(projects.feature.cloud)
            implementation(projects.feature.guest)
            implementation(projects.feature.imageViewer)
            implementation(projects.feature.memories)
            implementation(projects.feature.memoryEditor)
            implementation(projects.feature.nfc)
            implementation(projects.feature.settings)
            implementation(projects.feature.unpaired)
            implementation(projects.feature.us)
            implementation(projects.feature.wishDetails)
            implementation(projects.feature.wishForm)
            implementation(projects.feature.wishes)
            implementation(projects.resources)

            implementation(project.dependencies.platform(libs.koin.bom))
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        iosMain.dependencies {
            implementation(projects.core.storage.datastore)
        }
        jsMain.dependencies {
            npm("firebase", libs.versions.firebase.js.get())
            implementation(libs.wrappers.browser)

            implementation(projects.core.storage.js)
        }
        jvmMain.dependencies {
            implementation(projects.core.storage.datastore)
            implementation(libs.gson)
            implementation(libs.kotlinx.coroutines.swing)
        }
        jvmTest.dependencies {
            implementation(libs.roborazzi.compose.desktop)
            implementation(libs.compose.ui.test)
        }
    }
}

roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/jvmTest/screenshots"))
}

tasks.withType<Test>().configureEach {
    inputs.property("storageEmulator", providers.environmentVariable("FIREBASE_STORAGE_EMULATOR_HOST").orElse(""))
    inputs.property("firestoreEmulator", providers.environmentVariable("FIRESTORE_EMULATOR_HOST").orElse(""))
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}
