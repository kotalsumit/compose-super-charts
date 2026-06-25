import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import com.vanniktech.maven.publish.SonatypeHost

plugins {
    kotlin("multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("com.vanniktech.maven.publish")
}

val libraryVersion = "1.2.0"
val composeVersion = "1.10.2"
val composeMaterial3Version = "1.9.0"

group = "io.github.kotalsumit"
version = libraryVersion

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    
    iosX64()
    iosArm64()
    iosSimulatorArm64()
    
    sourceSets {
        val desktopMain by getting
        
        commonMain.dependencies {
            api("org.jetbrains.compose.runtime:runtime:$composeVersion")
            api("org.jetbrains.compose.foundation:foundation:$composeVersion")
            api("org.jetbrains.compose.ui:ui:$composeVersion")
            implementation("org.jetbrains.compose.material3:material3:$composeMaterial3Version")
            implementation("org.jetbrains.compose.components:components-resources:$composeVersion")
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
        }
    }
}

android {
    namespace = "com.composesupercharts"
    compileSdk = 36

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
    sourceSets["main"].resources.srcDirs("src/commonMain/resources")

    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

mavenPublishing {
    publishToMavenCentral(SonatypeHost.CENTRAL_PORTAL)
    signAllPublications()

    coordinates(
        groupId = "io.github.kotalsumit",
        artifactId = "compose-super-charts",
        version = libraryVersion
    )

    pom {
        name.set("Compose Super Charts")
        description.set("A Compose Multiplatform charting library for Android, iOS, and desktop.")
        inceptionYear.set("2026")
        url.set("https://github.com/kotalsumit/compose-super-charts")

        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }

        developers {
            developer {
                id.set("kotalsumit")
                name.set("Sumit Kotal")
                url.set("https://github.com/kotalsumit")
            }
        }

        scm {
            url.set("https://github.com/kotalsumit/compose-super-charts")
            connection.set("scm:git:git://github.com/kotalsumit/compose-super-charts.git")
            developerConnection.set("scm:git:ssh://git@github.com/kotalsumit/compose-super-charts.git")
        }
    }
}

tasks.withType<org.gradle.plugins.signing.Sign>().configureEach {
    onlyIf {
        gradle.startParameter.taskNames.none { taskName ->
            taskName.contains("MavenLocal")
        }
    }
}
