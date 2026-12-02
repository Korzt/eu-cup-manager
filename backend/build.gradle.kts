plugins {
    java
    id("org.springframework.boot") version "3.3.2"
    id("io.spring.dependency-management") version "1.1.6"
}

group = "com.eucup"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Spring Boot
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    developmentOnly("org.springframework.boot:spring-boot-devtools")

    // Database
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")

    // Utilities
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // Testing
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:junit-jupiter")
    testRuntimeOnly("com.h2database:h2")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// Calibration (Monte Carlo, ~30k matches) runs on its own: ./gradlew calibrationTest
tasks.test {
    useJUnitPlatform {
        excludeTags("calibration")
    }
}

val calibrationTest by tasks.registering(Test::class) {
    description = "Monte Carlo calibration of the match engine; checks docs/calibration.*"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("calibration")
    }
    systemProperty("eucup.calibration.buildDir", layout.buildDirectory.dir("calibration").get().asFile.absolutePath)
    systemProperty("eucup.calibration.docsDir", rootProject.projectDir.resolve("../docs").canonicalPath)
    systemProperty("eucup.calibration.update", project.hasProperty("updateCalibration").toString())
    testLogging {
        showStandardStreams = true
    }
    outputs.upToDateWhen { false }
}
