group = "app.choningo"

patches {
    about {
        name = "KakaoTalk Morphe Patches"
        description = "Custom Morphe patches for KakaoTalk 26.11.1+ (ad removal, chat utilities, ghost mode, updated-profile safe)"
        source = "https://github.com/choningo/kakaotalk-morphe-patches"
        author = "choningo"
        contact = "na"
        website = "https://github.com/choningo/kakaotalk-morphe-patches"
        license = "GNU General Public License v3.0"
    }
}

dependencies {
    // Used by JsonGenerator.
    implementation(libs.gson)
    implementation(kotlin("metadata-jvm"))

    // Required due to smali, or build fails. Can be removed once smali is bumped.
    implementation(libs.guava)

    implementation(libs.morphe.patches.library) {
        // The patcher-provided classpath supplies the matching Smali revision.
        exclude(group = "com.github.MorpheApp.smali")
    }

    implementation(libs.apksig)

    // ELF symbol lookup for native patches.
    implementation(libs.jelf)

    // Android API stubs defined here.
    compileOnly(project(":patches:stub"))
}

tasks {
    register<JavaExec>("checkStringResources") {
        description = "Checks resource strings for invalid formatting"

        dependsOn(build)

        classpath = sourceSets["main"].runtimeClasspath
        mainClass.set("app.morphe.patches.util.resource.CheckStringResourcesKt")
    }

    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"

        dependsOn(build)

        classpath = sourceSets["main"].runtimeClasspath
        mainClass.set("app.morphe.util.PatchListGeneratorKt")
    }
    // Used by gradle-semantic-release-plugin.
    publish {
        dependsOn("generatePatchesList")
    }
}

publishing {
    repositories {
        maven {
            name = "githubPackages"
            url = uri("https://maven.pkg.github.com/choningo/kakaotalk-morphe-patches")
            credentials(PasswordCredentials::class)
        }
    }
}

//apply(from = "strings-processing.gradle.kts")
