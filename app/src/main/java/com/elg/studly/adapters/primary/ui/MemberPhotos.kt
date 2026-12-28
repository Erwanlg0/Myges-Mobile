package com.elg.studly.adapters.primary.ui

import com.elg.studly.BuildConfig
import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole
import java.net.URI
import java.text.Normalizer

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")
private val civility = Regex("^(?:mme|mr|madame|monsieur|mlle|m)\\s+")

internal fun String.searchTerms(): List<String> =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
        .replace(accents, "").replace(separators, " ").trim()
        .split(' ').filter(String::isNotBlank)

private fun String.memberKey() = searchTerms().joinToString(" ")
    .replaceFirst(civility, "").split(' ').sorted()

internal class MemberPhotos(directory: List<DirectoryPerson>) {
    private val byName = directory.filter { it.role == DirectoryRole.Student }
        .groupBy { it.displayName.memberKey() }

    fun find(name: String, year: String?): String? {
        if (name.isBlank()) return null
        val records = byName[name.memberKey()] ?: return null
        val current = records.filter { year != null && it.year?.take(4) == year.take(4) }
        val candidates = current.ifEmpty { records }
        val id = candidates.map { it.studentId() }.distinct().singleOrNull() ?: return null
        return candidates.latestPhoto() ?: records.filter { it.studentId() == id }.latestPhoto()
    }

    // Directory IDs include the academic year even for the same student.
    private fun DirectoryPerson.studentId() = if (id.startsWith("Student:")) {
        id.substringAfter(':').substringAfter(':')
    } else id

    private fun List<DirectoryPerson>.latestPhoto() =
        filterNot { it.avatarUrl.isNullOrBlank() }.maxByOrNull { it.year.orEmpty() }?.avatarUrl
}

internal fun String?.directoryImageUrl(): String? {
    val url = this?.trim()?.takeIf(String::isNotEmpty) ?: return null
    if (url.startsWith("android.resource://")) return url
    return runCatching {
        val base = URI(BuildConfig.MYGES_API_BASE_URL.trimEnd('/') + "/")
        base.resolve(url).takeIf { it.scheme == "https" && it.host != null }?.toString()
    }.getOrNull()
}
