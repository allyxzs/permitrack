package com.permitrack.app

import com.permitrack.app.data.TextSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSearchTest {

    @Test
    fun normalizeRemovesAccentsAndCase() {
        assertEquals("camera localizacao", TextSearch.normalize("  Câmera LOCALIZAÇÃO "))
    }

    @Test
    fun searchIgnoresAccents() {
        assertTrue(TextSearch.matches("camera", "Câmera Pro", "com.exemplo.camera"))
        assertTrue(TextSearch.matches("localizacao", "Localização"))
        assertTrue(TextSearch.matches("NOTAS", "Bloco de Notas"))
    }

    @Test
    fun emptyQueryMatchesEverything() {
        assertTrue(TextSearch.matches("", "Qualquer app"))
        assertTrue(TextSearch.matches("   ", "Qualquer app"))
    }

    @Test
    fun nonMatchingQueryIsRejected() {
        assertFalse(TextSearch.matches("banco", "Bloco de Notas", "com.exemplo.notas"))
    }
}
