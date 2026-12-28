package com.elg.studly.adapters.primary.ui

import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemberPhotoTest {
    private val lea = DirectoryPerson(
        "Student:2026:42", "Mme DUPONT--ROY Léa", null, DirectoryRole.Student, "2026", "M1", "https://example.org/lea"
    )

    @Test
    fun repeatedYearsAndDifferentNameFormattingResolveToTheStudent() {
        val older = lea.copy(id = "Student:2025:42", year = "2025", avatarUrl = "https://example.org/old")
        val teacher = lea.copy(id = "Teacher:2026:9", role = DirectoryRole.Teacher)
        val index = MemberPhotos(listOf(older, teacher, lea))
        assertEquals(lea.avatarUrl, index.find("Lea Dupont-Roy", "2026-2027"))
        assertEquals(older.avatarUrl, index.find("Léa Dupont Roy", "2025"))
        assertEquals(lea.avatarUrl, index.find("Léa Dupont Roy", null))
    }

    @Test
    fun homonymsAreAmbiguousEvenWhenOnlyOneHasAPhoto() {
        val other = lea.copy(id = "Student:2026:99", avatarUrl = null)
        assertNull(MemberPhotos(listOf(lea, other)).find("Léa Dupont Roy", "2026"))
        assertNull(MemberPhotos(listOf(lea)).find("Léa Dupont", "2026"))
    }

    @Test
    fun anotherYearCanSupplyTheMissingPhotoOfTheSameStudent() {
        val older = lea.copy(id = "Student:2025:42", year = "2025")
        val index = MemberPhotos(listOf(older, lea.copy(avatarUrl = null)))
        assertEquals(lea.avatarUrl, index.find("Léa Dupont Roy", "2026"))
    }
}
