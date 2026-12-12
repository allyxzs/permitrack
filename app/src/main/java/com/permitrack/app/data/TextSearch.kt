package com.permitrack.app.data

import java.text.Normalizer

/**
 * Busca insensível a maiúsculas e acentos: "camera" encontra "Câmera",
 * "localizacao" encontra "Localização". Na 0.2.0 a pesquisa usava apenas
 * `contains(query, ignoreCase = true)`, então acentos precisavam ser
 * digitados exatamente.
 */
object TextSearch {

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()

    /** Verdadeiro se a consulta (vazia = tudo) aparece em algum dos campos. */
    fun matches(query: String, vararg fields: String): Boolean {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isEmpty()) return true
        return fields.any { normalize(it).contains(normalizedQuery) }
    }
}
