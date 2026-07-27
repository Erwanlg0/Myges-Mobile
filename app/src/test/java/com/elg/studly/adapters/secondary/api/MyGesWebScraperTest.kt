package com.elg.studly.adapters.secondary.api

import com.elg.studly.domain.model.DirectoryRole
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MyGesWebScraperTest {

    private val scraper = MyGesWebScraper(OkHttpClient())

    @Test
    fun `parseInitialPage extracts periods, groups, viewState, and student cards`() {
        val html = """
            <select id="j_idt169:periodSelect_input">
                <option value="3317922">2026-2027 - ESGI - MAS_SE1_000_ALT  - Semestre 1</option>
                <option value="3296605" selected="selected">2025-2026 - ESGI - BCH_SE3_000_ALT  - Semestre 3</option>
            </select>
            <table id="puidOptions">
                <tbody>
                    <tr>
                        <td><input id="puidOptions:0" name="puidOptions" type="radio" value="23129"><label for="puidOptions:0">&nbsp;3ESGI AL CL A ALT RO&nbsp;</label></td>
                        <td><input id="puidOptions:1" name="puidOptions" type="radio" value="19029"><label for="puidOptions:1">&nbsp;BCH_SE3_000_ALT Bachelor Architecture des logiciels&nbsp;</label></td>
                        <td><input id="puidOptions:2" name="puidOptions" type="radio" value="16428"><label for="puidOptions:2">&nbsp;BCH_SE3_000_ALT&nbsp;</label></td>
                    </tr>
                </tbody>
            </table>
            <input type="hidden" name="javax.faces.ViewState" id="javax.faces.ViewState" value="-6235680987593992616:6927432425630846444">
            <table class="mg_directory_block_container">
                <tr>
                    <td valign="middle" align="center" class="mg_directory_container"><img src="https://ges-dl.kordis.fr/public/img1.jpg" alt="" /></td>
                </tr>
                <tr>
                    <td valign="middle" align="center">
                        <div class="mg_directory_text">ADJIRI<br />Mohamed Racim</div>
                    </td>
                </tr>
            </table>
        """.trimIndent()

        val result = scraper.parseInitialPage(html)

        assertEquals(2, result.periods.size)
        assertEquals("3317922", result.periods[0].id)
        assertEquals("2026-2027 - ESGI - MAS_SE1_000_ALT  - Semestre 1", result.periods[0].label)

        assertEquals(3, result.groups.size)
        assertEquals("23129", result.groups[0].id)
        assertEquals("3ESGI AL CL A ALT RO", result.groups[0].label)
        assertEquals("19029", result.groups[1].id)
        assertEquals("BCH_SE3_000_ALT Bachelor Architecture des logiciels", result.groups[1].label)
        assertEquals("16428", result.groups[2].id)
        assertEquals("BCH_SE3_000_ALT", result.groups[2].label)

        assertEquals("-6235680987593992616:6927432425630846444", result.viewState)

        assertEquals(1, result.students.size)
        assertEquals("ADJIRI Mohamed Racim", result.students[0].displayName)
        assertEquals("https://ges-dl.kordis.fr/public/img1.jpg", result.students[0].avatarUrl)
        assertEquals(DirectoryRole.Student, result.students[0].role)
    }
}
