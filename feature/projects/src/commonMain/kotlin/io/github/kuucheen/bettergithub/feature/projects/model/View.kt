package io.github.kuucheen.bettergithub.feature.projects.model

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2ViewLayout
import kotlinx.serialization.Serializable

typealias ViewLayout = ProjectV2ViewLayout

@Immutable
@Serializable
data class SortKey(val fieldId: String, val descending: Boolean = false)

/** How far apart days are on a roadmap. */
enum class Zoom(val title: String, val dpPerDay: Float) { Month("Month", 12f), Quarter("Quarter", 5f), Year("Year", 1.8f) }

/**
 * What GitHub shows in a view but doesn't let apps change, and in the case of slices, sums and roadmap dates doesn't even
 * tell them. Changes to these are therefore remembered on this device.
 */
@Immutable
@Serializable
data class ViewArrangement(
    val groupBy: String? = null,
    /** The field whose values are the columns of a board. */
    val columnsBy: String? = null,
    val sortBy: List<SortKey> = emptyList(),
    val sliceBy: String? = null,
    /** Number fields that are added up in the header of every group. */
    val sums: Set<String> = emptySet(),
    /** Date or iteration fields between which an item is drawn on a roadmap. Null picks the first ones that fit. */
    val startField: String? = null,
    val targetField: String? = null,
    val zoom: Zoom = Zoom.Month,
)

/** One tab of a project. Fields are referred to by id. */
@Immutable
data class ProjectView(
    val id: String,
    val number: Int,
    val name: String,
    val layout: ViewLayout,
    val filter: String,
    val visibleFields: List<String>,
    val arrangement: ViewArrangement,
)
