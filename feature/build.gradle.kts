import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

// Every screen is a Compose library for the same four hosts.
subprojects {
    val screen = name.replace("-", "")
    pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
        extensions.configure<KotlinMultiplatformExtension> {
            targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
                namespace = "com.alad1nks.you2.feature.$screen"
                compileSdk {
                    version =
                        release(libs.versions.android.compileSdk.get().toInt()) {
                            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
                        }
                }
                minSdk = libs.versions.android.minSdk.get().toInt()
                compilerOptions { jvmTarget = JvmTarget.JVM_11 }
            }
            iosArm64()
            iosSimulatorArm64()
            jvm()
            js { browser() }

            sourceSets.commonMain.dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.components.resources)
                implementation(projects.resources)
            }
        }
    }
}

tasks.register("jvmTest") {
    group = "verification"
    description = "Runs the JVM tests for all screen modules."
    dependsOn(subprojects.map { "${it.path}:jvmTest" })
}
