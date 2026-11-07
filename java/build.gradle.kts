// ./gradlew run                       kjører eksempelet
// ./gradlew run --args="oppgaven din"  kjører din egen oppgave
// ./gradlew sjekk                      ett kort kall: virker nøkkelen og modellen?
plugins {
    application
}

if (JavaVersion.current() < JavaVersion.VERSION_21) {
    throw GradleException("Du trenger JDK 21 eller nyere. Denne Gradle kjører på ${JavaVersion.current()}.")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.anthropic:anthropic-java:3.6.0")
}

tasks.withType<JavaCompile> {
    // Java 21, uansett hvilken JDK (21 eller nyere) du har installert.
    options.release = 21
    options.encoding = "UTF-8"
}

application {
    mainClass = "nisseverksted.Main"
    applicationDefaultJvmArgs = listOf("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}

tasks.register<JavaExec>("sjekk") {
    group = "application"
    description = "Ett kort kall som viser at nøkkelen og modellen virker."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "nisseverksted.Sjekk"
    jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}
