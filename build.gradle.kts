plugins {
    kotlin("jvm") version "2.2.20"
    application
}

repositories { mavenCentral() }

dependencies {
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.postgresql:postgresql:42.7.10")
    testImplementation("junit:junit:4.13.2")
}

kotlin { jvmToolchain(21) }
application { mainClass.set("bonus.MainKt") }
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
        include("bonus/$level/**")
    }
}
