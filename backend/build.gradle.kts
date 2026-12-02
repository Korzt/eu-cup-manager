plugins {
    java
    jacoco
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

// Boot 3.3 pins Testcontainers 1.19, which speaks Docker API 1.32; Docker Engine 29 needs >= 1.40
extra["testcontainers.version"] = "1.21.4"

dependencies {
    // Spring Boot
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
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
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:junit-jupiter")
}

// Local runs use the dev profile (localhost Postgres from `docker compose up db`)
tasks.bootRun {
    systemProperty("spring.profiles.active", System.getProperty("spring.profiles.active") ?: "dev")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// ./gradlew test       unit + integration (integration needs Docker: Testcontainers Postgres)
// ./gradlew unitTest   unit only, no Docker
// Calibration (Monte Carlo, ~30k matches) runs on its own: ./gradlew calibrationTest
tasks.test {
    useJUnitPlatform {
        excludeTags("calibration")
    }
    finalizedBy(tasks.jacocoTestReport)
}

val unitTest by tasks.registering(Test::class) {
    description = "Unit tests only: no Docker needed"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        excludeTags("calibration", "integration")
    }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                // Line coverage, gated at the measured level rounded down (spec §4.4).
                // Measured 2026-12-02: 73.8% locally after E4 (66.2% after E3), 73.0% on
                // CI: a few stream/shutdown lines depend on timing. Gated on the lower
                // figure. Target 70% (F6) met.
                counter = "LINE"
                minimum = "0.72".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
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
