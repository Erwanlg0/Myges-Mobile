package com.elg.studly.adapters.secondary.api

import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole

data class ScrapedDirectoryOption(
    val id: String,
    val label: String
)

data class ScrapedDirectoryResult(
    val periods: List<ScrapedDirectoryOption>,
    val groups: List<ScrapedDirectoryOption>,
    val students: List<DirectoryPerson>,
    val viewState: String?
)

class MyGesWebScraper {
    internal fun parseInitialPage(html: String): ScrapedDirectoryResult {
        val periods = PERIOD_REGEX.findAll(html).map { match ->
            ScrapedDirectoryOption(id = match.groupValues[1], label = match.groupValues[2].trim())
        }.distinctBy { it.id }.toList()

        val groups = PUID_REGEX.findAll(html).map { match ->
            ScrapedDirectoryOption(id = match.groupValues[1], label = match.groupValues[2].trim())
        }.distinctBy { it.id }.toList()

        val viewState = VIEW_STATE_REGEX.find(html)?.groupValues?.get(1)
        val students = parseStudentsFromHtml(html)

        return ScrapedDirectoryResult(periods, groups, students, viewState)
    }

    internal fun parseStudentsFromHtml(htmlOrXml: String): List<DirectoryPerson> {
        return STUDENT_CARD_REGEX.findAll(htmlOrXml).map { match ->
            val avatarUrl = match.groupValues[1]
            val lastName = match.groupValues[2].trim()
            val firstName = match.groupValues[3].trim()
            val fullName = "$lastName $firstName"
            val id = "web:${avatarUrl.hashCode()}:${fullName.hashCode()}"
            DirectoryPerson(
                id = id,
                displayName = fullName,
                email = null,
                role = DirectoryRole.Student,
                year = null,
                groupName = null,
                avatarUrl = avatarUrl
            )
        }.toList()
    }

    companion object {
        private val PERIOD_REGEX = Regex("""<option [^>]*value="([^"]+)"[^>]*>(.*?)</option>""", RegexOption.DOT_MATCHES_ALL)
        private val PUID_REGEX = Regex("""<input [^>]*name="puidOptions"[^>]*value="([^"]+)"[^>]*>.*?<label [^>]*for="puidOptions:\d+">&nbsp;([^&]+)&nbsp;</label>""", RegexOption.DOT_MATCHES_ALL)
        private val VIEW_STATE_REGEX = Regex("""<input [^>]*name="javax\.faces\.ViewState"[^>]*value="([^"]+)"""")
        private val STUDENT_CARD_REGEX = Regex("""<table class="mg_directory_block_container">.*?<img [^>]*src="([^"]+)".*?<div class="mg_directory_text">\s*([^<]+)\s*<br\s*/?>\s*([^<]+)\s*</div>""", RegexOption.DOT_MATCHES_ALL)
    }
}
