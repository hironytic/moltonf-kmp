package com.hironytic.moltonfkmp.workspace

import kotlin.test.Test
import kotlin.test.assertEquals

class ConsiderationTableTest {
    private fun table(vararg rows: TableRow) =
        ConsiderationTable("t", "", listOf("a", "b", "c").map { TableColumn(it) }, rows.toList())

    @Test
    fun newTableHasAllCharactersAndOneEmptyRow() {
        val table = newConsiderationTable("title", listOf("a", "b"))
        assertEquals(listOf(TableColumn("a"), TableColumn("b")), table.columns)
        assertEquals(listOf(TableRow(table.rows.single().id)), table.rows)
    }

    @Test
    fun withCellSetsAndClearsOnlyTheCell() {
        val table = table(TableRow("1"), TableRow("2", cells = mapOf("a" to "x")))
        val filled = table.withCell("1", "a", "y")
        assertEquals(listOf(mapOf("a" to "y"), mapOf("a" to "x")), filled.rows.map { it.cells })
        assertEquals(table, filled.withCell("1", "a", ""))
    }

    @Test
    fun emptyColumnLabelRestoresTheDefault() {
        val table = table()
        val labeled = table.withColumnLabel("b", "B")
        assertEquals(listOf(null, "B", null), labeled.columns.map { it.label })
        assertEquals(table, labeled.withColumnLabel("b", ""))
    }

    @Test
    fun cellCandidatesAreDistinctWithTheSameRowFirst() {
        val table = table(
            TableRow("1", name = "name", cells = mapOf("a" to "x", "b" to "y"), remarks = "remarks"),
            TableRow("2", cells = mapOf("c" to "z", "b" to "y")),
        )
        assertEquals(listOf("x", "y", "z"), table.cellCandidates("1"))
        assertEquals(listOf("y", "z", "x"), table.cellCandidates("2"))
    }
}
