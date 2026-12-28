plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm {
        compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
    js(IR) {
        useEsModules()
        browser()
        binaries.executable()
    }
    if (System.getProperty("os.name").startsWith("Mac")) {
        listOf(iosArm64(), iosSimulatorArm64()).forEach {
            it.binaries.framework {
                baseName = "StudlyShared"
                isStatic = true
            }
        }
    }
}

tasks.register<Sync>("pages") {
    dependsOn("compileProductionExecutableKotlinJs")
    from(rootProject.file("web/public"))
    from(rootProject.file("app/src/main/ic_launcher-playstore.png")) {
        rename { "icon.png" }
    }
    from(rootProject.file("app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp")) {
        rename { "icon-192.webp" }
    }
    from(layout.buildDirectory.dir("compileSync/js/main/productionExecutable/kotlin")) {
        include("Studly-shared.mjs", "kotlin-kotlin-stdlib.mjs")
    }
    into(layout.buildDirectory.dir("pages"))
}

tasks.register<Zip>("pagesZip") {
    from(tasks.named("pages"))
    archiveFileName.set("Studly-PWA.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
}
