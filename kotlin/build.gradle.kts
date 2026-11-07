// ./gradlew run                       kjører eksempelet
// ./gradlew run --args="oppgaven din"  kjører din egen oppgave
// ./gradlew sjekk                      ett kort kall: virker nøkkelen og modellen?
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    application
}

if (JavaVersion.current() < JavaVersion.VERSION_21) {
    throw GradleException("Du trenger JDK 21 eller nyere. Denne Gradle kjører på ${JavaVersion.current()}.")
}

repositories {
    mavenCentral()
}

dependencies {
    // Anthropic sitt offisielle Java-SDK, som virker like godt fra Kotlin.
    implementation("com.anthropic:anthropic-java:3.6.0")
}

// Java 21, uansett hvilken JDK (21 eller nyere) du har installert.
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }
}

tasks.withType<JavaCompile> {
    options.release = 21
}

application {
    mainClass = "nisseverksted.MainKt"
    applicationDefaultJvmArgs = listOf("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}

tasks.register<JavaExec>("sjekk") {
    group = "application"
    description = "Ett kort kall som viser at nøkkelen og modellen virker."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "nisseverksted.SjekkKt"
    jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}
