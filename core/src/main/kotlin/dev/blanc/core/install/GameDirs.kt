package dev.blanc.core.install

import java.io.File

/** Standard .minecraft-style layout under [root]. */
class GameDirs(val root: File) {
    val versions = File(root, "versions")
    val libraries = File(root, "libraries")
    val assets = File(root, "assets")

    fun versionJson(id: String) = File(versions, "$id/$id.json")
    fun versionJar(id: String) = File(versions, "$id/$id.jar")
    fun libraryFile(path: String) = File(libraries, path)
}
