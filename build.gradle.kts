plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("plugin.spring") version "2.2.20"
    id("org.springframework.boot") version "3.5.16"
}

group = "io.github.zmxcrr"
version = "1.0.0"

repositories { mavenCentral() }

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.16"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation(kotlin("reflect"))
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.postgresql:postgresql:42.7.10")
    testImplementation("junit:junit:4.13.2")
}

kotlin { jvmToolchain(21) }
springBoot { mainClass.set("io.github.zmxcrr.bonus.MainKt") }
tasks.register("resolveTestDependencies") {
    doLast { configurations.testRuntimeClasspath.get().files }
}

tasks.test { useJUnit() }
tasks.withType<Test>().configureEach {
    systemProperty("app.classpath", sourceSets.main.get().runtimeClasspath.asPath)
}
for (level in listOf("unit", "api", "contract", "system")) {
    tasks.register<Test>("${level}Test") {
        description = "Run $level tests"
        group = "verification"
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnit()
        include("io/github/zmxcrr/bonus/$level/**")
    }
}
