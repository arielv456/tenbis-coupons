plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// Live check against the real 10bis site. Not part of `test`: it needs the network,
// and in login mode it needs me at the keyboard.
//   ./gradlew -q --console=plain :tenbis-client:smokeTest                 (Cloudflare probe, no login)
//   ./gradlew -q --console=plain :tenbis-client:smokeTest -Pmode=login    (email + code, then read calls)
//   add -Prefresh=true to also try the session refresh call
tasks.register<JavaExec>("smokeTest") {
    group = "verification"
    description = "Live check against 10bis: Cloudflare probe, or an interactive login with -Pmode=login."
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("tenbis.client.smoke.SmokeTestKt")
    standardInput = System.`in`
    // The program reports its own result; don't bury it under a Gradle failure block.
    isIgnoreExitValue = true
    args(
        (project.findProperty("mode") as String?) ?: "probe",
        "refresh=" + ((project.findProperty("refresh") as String?) ?: "false"),
    )
}
