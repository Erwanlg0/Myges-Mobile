package com.elg.studly.adapters.secondary.api

import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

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

@Singleton
class MyGesWebScraper @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    suspend fun fetchDirectoryPage(webCookie: String? = null): ScrapedDirectoryResult? {
        val requestBuilder = Request.Builder()
            .url("https://myges.fr/student/student-directory")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")

        if (!webCookie.isNullOrBlank()) {
            requestBuilder.header("Cookie", webCookie)
        }

        val response = runCatching { okHttpClient.newCall(requestBuilder.build()).execute() }.getOrNull() ?: return null
        if (!response.isSuccessful) return null
        val html = response.body?.string() ?: return null
        return parseInitialPage(html)
    }

    suspend fun fetchGroupStudents(
        groupId: String,
        viewState: String,
        webCookie: String? = null
    ): List<DirectoryPerson> {
        val formBody = FormBody.Builder()
            .add("javax.faces.partial.ajax", "true")
            .add("javax.faces.source", "puidOptions")
            .add("javax.faces.partial.execute", "puidOptions")
            .add("javax.faces.partial.render", "studentDirectoryWidget:studentDirectoryDataGrid")
            .add("javax.faces.behavior.event", "valueChange")
            .add("javax.faces.partial.event", "change")
            .add("studentDirectoryForm", "studentDirectoryForm")
            .add("puidOptions", groupId)
            .add("javax.faces.ViewState", viewState)
            .build()

        val requestBuilder = Request.Builder()
            .url("https://myges.fr/student/student-directory")
            .post(formBody)
            .header("Accept", "application/xml, text/xml, */*; q=0.01")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Faces-Request", "partial/ajax")

        if (!webCookie.isNullOrBlank()) {
            requestBuilder.header("Cookie", webCookie)
        }

        val response = runCatching { okHttpClient.newCall(requestBuilder.build()).execute() }.getOrNull() ?: return emptyList()
        if (!response.isSuccessful) return emptyList()
        val xml = response.body?.string() ?: return emptyList()
        return parseStudentsFromHtml(xml)
    }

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
