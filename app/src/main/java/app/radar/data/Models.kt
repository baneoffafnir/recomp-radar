package app.radar.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The source catalog: bundled in assets/sources.json and refreshed from GitHub. */
@Serializable
data class Catalog(
    val schema: Int = 1,
    val categories: List<Category> = emptyList(),
    val sources: List<Source> = emptyList(),
)

@Serializable
data class Category(
    val id: String,
    val title: String,
    val color: String,
    val icon: String = "",
    val about: String = "",
)

@Serializable
data class Source(
    val id: String,
    val category: String,
    val name: String,
    val type: String = "rss",
    val url: String = "",
    val site: String = "",
    val kind: String = "article",
    val include: String? = null,
    val exclude: String? = null,
    val limit: Int = 15,
    val maxAgeDays: Int = 90,
    val noShorts: Boolean = false,
    val enabled: Boolean = true,
    /** Own sources only: notify about new items from this source (catalog sources follow their category). */
    val notify: Boolean = false,
    // github_search only
    val query: String = "",
    val createdDays: Int = 45,
    val minStars: Int = 40,
)

/** Sources the user added; stored on the device only, never in the catalog. */
val Source.isOwn: Boolean get() = id.startsWith(OWN_PREFIX)
const val OWN_PREFIX = "user:"
const val MY_SOURCES = "mine"

@Serializable
enum class Kind {
    @SerialName("article") Article,
    @SerialName("video") Video,
    @SerialName("release") Release,
    @SerialName("repo") Repo;

    companion object {
        fun of(s: String) = when (s) {
            "video" -> Video
            "release" -> Release
            "repo" -> Repo
            else -> Article
        }
    }
}

@Serializable
data class Item(
    val id: String,
    val title: String,
    val url: String,
    val sourceId: String,
    val sourceName: String,
    val category: String,
    val kind: Kind,
    val published: Long,
    val image: String? = null,
    val summary: String? = null,
    val stars: Int? = null,
    /** When this app first saw the item; drives the "new" marker and notifications. */
    val firstSeen: Long = 0,
)

/** Outcome of the last fetch of one source, shown on the Sources screen. */
@Serializable
data class SourceStatus(
    val ok: Boolean,
    val count: Int,
    val checkedAt: Long,
    val error: String? = null,
)
