package com.chrismdz.vinylplayer.data

import java.io.File

/** A folder holding music, with how many songs are directly in it. */
data class LibraryFolder(val path: String, val songCount: Int) {
    val name: String get() = File(path).name.ifBlank { path }
}

object LibraryFolders {
    /** The folder a file is in; null when only its name is known. */
    fun of(file: MusicFile): String? = file.filePath?.let { File(it).parent }

    fun list(files: List<MusicFile>): List<LibraryFolder> = files.mapNotNull(::of)
        .groupingBy { it }.eachCount()
        .map { (path, count) -> LibraryFolder(path, count) }
        .sortedBy { it.path.lowercase() }

    fun without(files: List<MusicFile>, excluded: Set<String>): List<MusicFile> =
        if (excluded.isEmpty()) files else files.filterNot { of(it) in excluded }
}
