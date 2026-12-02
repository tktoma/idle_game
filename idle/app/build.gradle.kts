plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

group = "org.example"
// La version du jeu (version 0.126) : la même partout, posée une fois dans le projet racine.
version = rootProject.version

repositories {
    mavenCentral()
}

// Les bots (version 0.84) : le profil de test les fait jouer la partie en cours (section « Bots »). Depuis la
// version 0.126, ils ne sont ajoutés qu'au lancement de « runTest » : ni « run » ni la distribution (installDist,
// distZip) ne les emportent, comme le promet bots/README.md. Sans eux, la section « Bots » le dit et ne fait rien.
val testProfileBots: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME)) }
}

dependencies {
    implementation(project(":ui"))
    testProfileBots(project(":bots"))
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

javafx {
    version = "21"
    modules("javafx.controls")
}

application {
    mainClass = "idle.app.Main"
}

tasks.test {
    useJUnitPlatform()
}

// Profil de test : « runTest » lance le jeu comme « run », avec en plus l'argument --test,
// qui affiche la barre d'outils de test dans la fenêtre.
tasks.register("runTest") {
    group = "application"
    description = "Lance le jeu avec le profil de test (temps accéléré, ressources gratuites)."
    dependsOn("run")
}

// Profil test UI (version 0.248) : « runTestUi » lance le jeu avec l'argument --test-ui : une partie préparée, sans
// sauvegarde ni gains, et un panneau qui passe chaque combinaison de skins d'un onglet par chacun de ses états.
tasks.register("runTestUi") {
    group = "application"
    description = "Lance le jeu avec le profil test UI (combinaisons de skins, sans gains ni sauvegarde)."
    dependsOn("run")
}

tasks.named<JavaExec>("run") {
    val launched = gradle.startParameter.taskNames.map { it.substringAfterLast(':') }
    if ("runTest" in launched) {
        args("--test")
        classpath(testProfileBots)
    }
    if ("runTestUi" in launched) args("--test-ui")
}
// Version 0.337 : le jeu final, à donner aux joueurs. « jeuFinal » construit un dossier avec un exécutable et son
// propre Java (aucun Java à installer), puis le met dans un zip : app/build/distributions/Idle-<version>-<système>.zip.
// Il part de la distribution (installDist), qui n'emporte pas les bots ; le lanceur passe -Didle.release=true, et le
// jeu ignore alors --test (panneau de triche, bots) et --test-ui, et ne lit pas le fichier d'équilibrage.
// L'exécutable est celui du système où la tâche tourne : sous Windows, Idle\Idle.exe ; sous Linux, Idle/bin/Idle ;
// sous macOS, Idle.app.
val jeuFinalImage = tasks.register<Exec>("jeuFinalImage") {
    group = "distribution"
    description = "Construit le dossier du jeu final (exécutable et Java compris), sans bots ni outils de test."
    dependsOn("installDist")
    val lib = layout.buildDirectory.dir("install/app/lib").get().asFile
    val out = layout.buildDirectory.dir("jeu-final").get().asFile
    val mainJar = "app-${project.version}.jar"
    val windows = System.getProperty("os.name").lowercase().contains("windows")
    val jpackage = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(21) }
        .map { it.metadata.installationPath.file("bin/" + if (windows) "jpackage.exe" else "jpackage").asFile.path }
    inputs.dir(lib)
    outputs.dir(out)
    doFirst {
        out.deleteRecursively()
        executable = jpackage.get()
        args("--type", "app-image", "--name", "Idle", "--input", lib.path, "--main-jar", mainJar,
            "--main-class", "idle.app.Main", "--java-options", "-Didle.release=true", "--dest", out.path,
            "--jlink-options", "--strip-debug --no-header-files --no-man-pages --strip-native-commands")
    }
}

tasks.register<Zip>("jeuFinal") {
    group = "distribution"
    description = "Le jeu final dans un zip : app/build/distributions/Idle-<version>-<système>.zip."
    dependsOn(jeuFinalImage)
    val system = System.getProperty("os.name").lowercase().let {
        when { it.contains("windows") -> "windows"; it.contains("mac") -> "macos"; else -> "linux" }
    }
    archiveFileName = "Idle-${project.version}-$system.zip"
    destinationDirectory = layout.buildDirectory.dir("distributions")
    from(layout.buildDirectory.dir("jeu-final"))
}
