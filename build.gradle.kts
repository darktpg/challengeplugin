plugins { java }

group = "de.challengeplugin"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT")
    implementation("org.mongodb:mongodb-driver-sync:5.6.1")
}

java { toolchain.languageVersion = JavaLanguageVersion.of(21) }

// Dashboard und OBS-Seiten (web/) werden mitgebaut und landen in der Jar. Braucht Node.js.
val npm = if (System.getProperty("os.name").lowercase().contains("windows")) "npm.cmd" else "npm"
val webInstall by tasks.registering(Exec::class) {
    workingDir = file("web")
    commandLine(npm, "ci", "--no-audit", "--no-fund")
    inputs.files("web/package.json", "web/package-lock.json")
    outputs.file("web/node_modules/.package-lock.json")
}
val webBuild by tasks.registering(Exec::class) {
    dependsOn(webInstall)
    workingDir = file("web")
    commandLine(npm, "run", "build")
    inputs.files(fileTree("web") { exclude("node_modules", "dist") })
    outputs.dir("web/dist")
}

tasks {
    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release = 17
        options.compilerArgs.addAll(listOf("-Xmaxerrs", "2000"))
    }
    processResources {
        filteringCharset = "UTF-8"
        from(webBuild) { into("web") }
        val v = project.version.toString()
        inputs.property("version", v)
        filesMatching("plugin.yml") { expand("version" to v) }
    }
    jar {
        archiveFileName = "ChallengePlugin-${project.version}.jar"
        // Der MongoDB-Treiber wird mitgeliefert, MySQL bringt Paper selbst mit.
        from(configurations.runtimeClasspath.map { cp -> cp.map { zipTree(it) } }) {
            exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "META-INF/versions/**", "**/module-info.class", "org/slf4j/**")
        }
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }
}
