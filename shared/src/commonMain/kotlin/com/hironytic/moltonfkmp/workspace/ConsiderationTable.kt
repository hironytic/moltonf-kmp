package com.hironytic.moltonfkmp.workspace

import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable

/** A user-made table on the consideration screen: characters in columns and free items in rows. */
@Serializable
data class ConsiderationTable(
    val id: String,
    val title: String,
    /** The character columns in their display order. */
    val columns: List<TableColumn>,
    val rows: List<TableRow>,
)

@Serializable
data class TableColumn(
    val avatarId: String,
    /** The heading entered by the user, or null to use the character's default one. */
    val label: String? = null,
)

@Serializable
data class TableRow(
    val id: String,
    /** The item name shown at the head of the row. */
    val name: String = "",
    /** Contents of the character cells, keyed by avatar ID; empty cells have no entry. */
    val cells: Map<String, String> = emptyMap(),
    val remarks: String = "",
)

fun newTableRow(): TableRow = TableRow(id = Uuid.random().toString())

/** Creates a table with a column for each of [avatarIds] and one empty row. */
fun newConsiderationTable(title: String, avatarIds: List<String>): ConsiderationTable = ConsiderationTable(
    id = Uuid.random().toString(),
    title = title,
    columns = avatarIds.map { TableColumn(it) },
    rows = listOf(newTableRow()),
)

fun ConsiderationTable.updateRow(rowId: String, update: (TableRow) -> TableRow): ConsiderationTable =
    copy(rows = rows.map { if (it.id == rowId) update(it) else it })

/** Sets the content of a character cell; an empty [text] clears it. */
fun ConsiderationTable.withCell(rowId: String, avatarId: String, text: String): ConsiderationTable =
    updateRow(rowId) { it.copy(cells = if (text.isEmpty()) it.cells - avatarId else it.cells + (avatarId to text)) }

/** Sets the heading of a character column; an empty [label] restores the default one. */
fun ConsiderationTable.withColumnLabel(avatarId: String, label: String): ConsiderationTable =
    copy(columns = columns.map { if (it.avatarId == avatarId) it.copy(label = label.ifEmpty { null }) else it })

/**
 * The distinct contents of the character cells in the table, offered as candidates when filling a
 * cell of the row [rowId]. Those used in the same row come first, as they are the likeliest.
 */
fun ConsiderationTable.cellCandidates(rowId: String): List<String> {
    val (sameRow, otherRows) = rows.partition { it.id == rowId }
    return (sameRow + otherRows)
        .flatMap { row -> columns.mapNotNull { row.cells[it.avatarId] } }
        .distinct()
}
