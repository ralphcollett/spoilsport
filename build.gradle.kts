plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation(kotlin("test"))
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.jsoup:jsoup:1.24.1")
    testImplementation("com.microsoft.playwright:playwright:1.65.2")
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "spoilsport.MainKt"
}

// Installs the Chromium build Playwright drives in the browser tests (plus its OS packages on CI).
val installBrowsers = tasks.register<JavaExec>("installBrowsers") {
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "com.microsoft.playwright.CLI"
    args = if (System.getenv("CI") != null) listOf("install", "--with-deps", "chromium") else listOf("install", "chromium")
}

tasks.test {
    useJUnitPlatform()
    dependsOn(installBrowsers)
    // Only Chromium is used; stop Playwright downloading every browser on first use.
    environment("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")
}
