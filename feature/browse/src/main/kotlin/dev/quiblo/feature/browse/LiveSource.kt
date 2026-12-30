package dev.quiblo.feature.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import dev.quiblo.core.model.Category

data class LiveSource(val id: Long, val name: String, val selected: Boolean)

private val spanish = mapOf(
    "animation" to "Animación", "auto" to "Autos", "business" to "Negocios",
    "classic" to "Clásicos", "comedy" to "Comedia", "cooking" to "Cocina",
    "culture" to "Cultura", "documentary" to "Documentales", "education" to "Educación",
    "entertainment" to "Entretenimiento", "family" to "Familia", "fashion" to "Moda",
    "general" to "General", "kids" to "Infantiles", "legislative" to "Legislativo",
    "lifestyle" to "Estilo de vida", "movies" to "Películas", "music" to "Música",
    "news" to "Noticias", "outdoor" to "Aire libre", "relax" to "Relajación",
    "religious" to "Religión", "science" to "Ciencia", "series" to "Series",
    "shop" to "Compras", "sports" to "Deportes", "travel" to "Viajes",
    "undefined" to "Sin categoría", "weather" to "Clima", "xxx" to "Adultos",
    "public" to "Públicos", "health" to "Salud", "technology" to "Tecnología",
)

internal fun spanishCategory(title: String) = title.split(';').joinToString(" · ") {
    spanish[it.trim().lowercase()] ?: it.trim()
}

@Composable
fun localizedCategories(categories: List<Category>): List<Category> {
    val language = LocalConfiguration.current.locales[0].language
    return remember(categories, language) {
        if (language != "es") categories else categories.map {
            if (!it.customName.isNullOrBlank() || it.title == Category.UNGROUPED_TITLE) it
            else it.copy(customName = spanishCategory(it.title))
        }
    }
}
