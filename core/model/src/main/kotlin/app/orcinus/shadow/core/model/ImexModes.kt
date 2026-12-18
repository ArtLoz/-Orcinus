package app.orcinus.shadow.core.model

/**
 * ImexRole of IMEXHelpers.hpp, in kImexRoleTable's order, with the letter the
 * role carries in imex_mode_active_tools ("0:P,1:C,2:M,3:S"). The table order
 * is the order the modes editor cycles its tiles through and lists its legend in.
 */
enum class ImexRole(val letter: Char) {
    PRIMARY('P'),
    COPY('C'),
    MIRROR('M'),
    SPAN('S'),
}

/**
 * imex_role_from_suffix(): anything that is not exactly one of the table's
 * letters is Copy, the historical fallback.
 */
fun imexRoleFromSuffix(suffix: String): ImexRole =
    if (suffix.length == 1) ImexRole.entries.firstOrNull { it.letter == suffix[0] } ?: ImexRole.COPY else ImexRole.COPY

/** std::stoi(): the number the text starts with, after its leading spaces; null for none. */
private fun stoi(text: String): Int? {
    val trimmed = text.trimStart()
    var end = 0
    if (end < trimmed.length && (trimmed[end] == '-' || trimmed[end] == '+')) end++
    while (end < trimmed.length && trimmed[end].isDigit()) end++
    return trimmed.substring(0, end).toIntOrNull()
}

/**
 * parse_imex_active_tools(): the physical heads of a mode's active tools and
 * their roles, in the order the string lists them; a bare token is Copy here
 * (the "bare == Primary" rule lives in [imexPrimaryToolForMode]).
 */
fun parseImexActiveTools(activeTools: String): List<Pair<Int, ImexRole>> {
    if (activeTools.isEmpty()) return emptyList()
    val out = ArrayList<Pair<Int, ImexRole>>()
    for (raw in activeTools.split(',')) {
        val token = raw.trim()
        if (token.isEmpty()) continue
        val colon = token.indexOf(':')
        val phys = stoi(if (colon < 0) token else token.substring(0, colon)) ?: continue
        if (phys < 0 || phys >= MAXIMUM_EXTRUDER_NUMBER) continue
        out += phys to if (colon < 0) ImexRole.COPY else imexRoleFromSuffix(token.substring(colon + 1))
    }
    return out
}

/**
 * imex_primary_tool_for_mode(): the head marked Primary, or for an old
 * string the first bare index; -1 for none.
 */
fun imexPrimaryToolForMode(activeTools: String): Int {
    if (activeTools.isEmpty()) return -1
    var firstBare = -1
    for (raw in activeTools.split(',')) {
        val token = raw.trim()
        if (token.isEmpty()) continue
        val colon = token.indexOf(':')
        val index = stoi(if (colon < 0) token else token.substring(0, colon)) ?: continue
        if (index < 0) continue
        if (colon < 0) {
            // Backwards-compat: a bare index is Primary.
            if (firstBare < 0) firstBare = index
            continue
        }
        if (imexRoleFromSuffix(token.substring(colon + 1)) == ImexRole.PRIMARY) return index
    }
    return firstBare
}

/**
 * A row of IMEXModesCtrl: the mode's [name] (the reserved Primary row's is
 * fixed), the role of every tool that takes part ([roles], all_tool_roles, a
 * tool absent from it Inactive), its [gcode], and the name the row was built
 * with ([origName]), which a delete reports along with the current one.
 */
data class ImexModeRow(
    val name: String,
    val roles: Map<Int, ImexRole>,
    val gcode: String,
    val primary: Boolean = false,
    val origName: String = name,
)

/**
 * The editing of the printer's IDEX/IQEX mode table, as IMEXModesCtrl does
 * it: the rows ([rows], the Primary row first), and the tool grid, [columns]
 * tools per gantry, [gantries] gantries, and the corner tool 1 occupies
 * ([layout], ImexToolLayout: 0 front-left, 1 front-right, 2 rear-left,
 * 3 rear-right).
 */
data class ImexModesTable(
    val rows: List<ImexModeRow>,
    val columns: Int = 1,
    val gantries: Int = 1,
    val layout: Int = 0,
) {
    /**
     * get_mode_data(): every row produces exactly one entry of each vector; a
     * name that arrives empty takes a generated one.
     */
    fun modeData(): Triple<List<String>, List<String>, List<String>> {
        val names = ArrayList<String>()
        val tools = ArrayList<String>()
        val gcodes = ArrayList<String>()
        for (row in rows) {
            var name = if (row.primary) Imex.PRIMARY else row.name
            if (name.isEmpty()) name = uniqueModeName(names)
            names += name
            tools += activeToolsString(row.roles)
            gcodes += row.gcode
        }
        return Triple(names, tools, gcodes)
    }

    /**
     * unique_mode_name(): [base] and " N" for the lowest N >= 2 no row and no
     * name of [alsoTaken] already uses. Mode names are identifiers, so this is
     * not translated.
     */
    fun uniqueModeName(alsoTaken: List<String>, base: String = "Mode"): String {
        var n = 2
        while (true) {
            val candidate = "$base $n"
            if (candidate !in alsoTaken && rows.none { !it.primary && it.name == candidate }) return candidate
            n++
        }
    }

    /**
     * fix_row_name(): the name of the row at [index] once its edit is
     * committed, when it is empty, the reserved Primary name in any case, or
     * one another row already carries; null when it can stay.
     */
    fun fixedRowName(index: Int): String? {
        val row = rows.getOrNull(index)?.takeUnless { it.primary } ?: return null
        val name = row.name
        // Case-insensitive: a row named "Primary" works, but its menu entry reads the same as the built-in Primary's.
        val reserved = name.equals(Imex.PRIMARY, ignoreCase = true)
        val taken = rows.withIndex().any { (at, other) -> at != index && !other.primary && other.name == name }
        if (name.isNotEmpty() && !reserved && !taken) return null
        var base = name
        // "copy 2" taken becomes "copy 3", not "copy 2 2".
        val space = base.lastIndexOf(' ')
        if (space > 0 && space + 1 < base.length && base.substring(space + 1).all { it in '0'..'9' }) base = base.substring(0, space)
        return if (name.isEmpty() || reserved) uniqueModeName(emptyList()) else uniqueModeName(emptyList(), base)
    }

    /** The table with the row at [index] given its fixed name, when it needs one ([fixedRowName]). */
    fun withFixedRowName(index: Int): ImexModesTable {
        val fixed = fixedRowName(index) ?: return this
        return copy(rows = rows.mapIndexed { at, row -> if (at == index) row.copy(name = fixed) else row })
    }

    /**
     * suggested_mode_names(): the names the tool grid can carry, minus those a
     * row already takes, the row at [skip] aside.
     */
    fun suggestedModeNames(skip: Int = -1): List<String> {
        val pool = mutableListOf("copy", "mirror")
        // Four carriages to drive, however they are arranged.
        if (columns * gantries >= 4) pool += listOf("iq-copy", "iq-mirror")
        // Multicolor needs a Span partner beside the primary, and a second gantry to copy the pair onto.
        if (columns >= 2 && gantries >= 2) pool += listOf("mc-copy", "mc-mirror")
        return pool.filter { candidate -> rows.withIndex().none { (at, row) -> !row.primary && at != skip && row.name == candidate } }
    }

    /** role_offered(): Span needs a second gantry to be a partner across. */
    fun roleOffered(role: ImexRole): Boolean = if (role == ImexRole.SPAN) gantries >= 2 else true

    /**
     * role_allowed_on_tile(): only one tile may hold Primary, and Span only a
     * tile sharing the Primary's gantry.
     */
    fun roleAllowedOnTile(role: ImexRole, tool: Int, otherPrimary: Boolean, primaryGantry: Int): Boolean {
        if (!roleOffered(role)) return false
        if (role == ImexRole.PRIMARY) return !otherPrimary
        if (role == ImexRole.SPAN) return primaryGantry >= 0 && tool / columns == primaryGantry
        return true
    }

    /**
     * The grid's tools as add_row() lays them out: top = rear (high Y), the
     * corner of tool 1 from [layout]; one list per row of tiles.
     */
    fun gridRows(): List<List<Int>> {
        val flipX = layout == 1 || layout == 3
        val flipY = layout == 2 || layout == 3
        return (gantries - 1 downTo 0).map { row ->
            (0 until columns).map { column ->
                val rawRow = if (flipY) gantries - 1 - row else row
                val rawColumn = if (flipX) columns - 1 - column else column
                rawRow * columns + rawColumn
            }
        }
    }

    /**
     * Whether the tile of [tool] in the row at [index] takes a tap: never on
     * the reserved Primary row, nor the tile that holds Primary.
     */
    fun tileEnabled(index: Int, tool: Int): Boolean {
        val row = rows.getOrNull(index) ?: return false
        return !row.primary && row.roles[tool] != ImexRole.PRIMARY
    }

    /**
     * A tap on the tile of [tool] in the row at [index]: Inactive → Primary →
     * Copy → Mirror → Span → Inactive, skipping whatever the tile may not
     * take right now.
     */
    fun cycleTile(index: Int, tool: Int): ImexModesTable {
        if (!tileEnabled(index, tool)) return this
        val row = rows[index]
        val tiles = (0 until columns * gantries)
        var otherPrimary = false
        var primaryGantry = -1
        for (other in tiles) {
            if (row.roles[other] == ImexRole.PRIMARY) {
                if (other != tool) otherPrimary = true
                primaryGantry = other / columns
            }
        }
        val next = nextTileRole(row.roles[tool]) { roleAllowedOnTile(it, tool, otherPrimary, primaryGantry) }
        val roles = if (next != null) row.roles + (tool to next) else row.roles - tool
        return copy(rows = rows.mapIndexed { at, it -> if (at == index) it.copy(roles = roles.toSortedMap()) else it })
    }

    /**
     * next_tile_role(): the role after [current] in kImexRoleTable's order
     * that [allowed] takes, Inactive (null) once the table runs out.
     */
    private fun nextTileRole(current: ImexRole?, allowed: (ImexRole) -> Boolean): ImexRole? {
        val start = if (current == null) 0 else current.ordinal + 1
        for (index in start until ImexRole.entries.size) {
            if (allowed(ImexRole.entries[index])) return ImexRole.entries[index]
        }
        return null
    }

    /** add_row() of "Add Mode": a generated name, tool 1 Primary, no G-code. */
    fun withAddedRow(): ImexModesTable {
        val name = uniqueModeName(emptyList())
        return copy(rows = rows + ImexModeRow(name, sortedMapOf(0 to ImexRole.PRIMARY), "", primary = false, origName = name))
    }

    /**
     * remove_row(): the table without the row at [index], and every name the
     * row could be known by (its build-time name and its current one) that no
     * surviving row still carries; the plates set to them are stale.
     */
    fun withoutRow(index: Int): Pair<ImexModesTable, List<String>> {
        val row = rows.getOrNull(index)?.takeUnless { it.primary } ?: return this to emptyList()
        val remaining = rows.filterIndexed { at, _ -> at != index }
        val removed = listOf(row.origName, row.name).filter(String::isNotEmpty).distinct()
            .filterNot { name -> remaining.any { if (it.primary) name == Imex.PRIMARY else it.name == name } }
        return copy(rows = remaining) to removed
    }

    /**
     * row_differs_from_parent(): the row at [index] differs from the saved
     * preset's row there ([saved], names, tools and G-codes); false where the
     * saved preset has no such row. The Primary row's name does not count.
     */
    fun rowDiffersFromSaved(index: Int, saved: ImexSavedModes): Boolean {
        if (index < 0 || index >= saved.names.size) return false
        val row = rows.getOrNull(index) ?: return false
        if (!row.primary && row.name != saved.names[index]) return true
        if (index < saved.tools.size && activeToolsString(row.roles) != saved.tools[index]) return true
        if (index < saved.gcodes.size && row.gcode != saved.gcodes[index]) return true
        return false
    }

    /**
     * reset_row_to_parent(): the row at [index] back to the saved preset's
     * row there; its saved name yields to another row that took it since.
     */
    fun withRowReset(index: Int, saved: ImexSavedModes): ImexModesTable {
        if (index < 0 || index >= saved.names.size) return this
        val row = rows.getOrNull(index) ?: return this
        var reset = row
        if (!row.primary) reset = reset.copy(name = saved.names[index])
        if (index < saved.gcodes.size) reset = reset.copy(gcode = saved.gcodes[index])
        if (index < saved.tools.size) reset = reset.copy(roles = rolesForMode(saved.tools[index]))
        val table = copy(rows = rows.mapIndexed { at, it -> if (at == index) reset else it })
        return if (row.primary) table else table.withFixedRowName(index)
    }

    companion object {
        /**
         * load_from_config(): the Primary row first and non-deletable, with
         * the table's "primary" row's tools and G-code, then every other row of
         * imex_mode_names, a sibling array too short for it padded with an
         * empty string (imex_mode_table()).
         */
        fun load(names: List<String>, tools: List<String>, gcodes: List<String>, columns: Int, gantries: Int, layout: Int): ImexModesTable {
            val primaryIndex = names.indexOf(Imex.PRIMARY)
            var table = ImexModesTable(emptyList(), columns.coerceAtLeast(1), gantries.coerceAtLeast(1), layout)
            table = table.withRow(Imex.PRIMARY, tools.getOrElse(primaryIndex) { "" }, gcodes.getOrElse(primaryIndex) { "" }, primary = true)
            names.forEachIndexed { index, name ->
                if (index != primaryIndex) table = table.withRow(name, tools.getOrElse(index) { "" }, gcodes.getOrElse(index) { "" }, primary = false)
            }
            return table
        }

        /**
         * IMEXModesCtrl::roles_for_mode(): the slicer's reading of a mode's
         * active tools, its primary promoted, never a tool the list does not have.
         */
        fun rolesForMode(activeTools: String): Map<Int, ImexRole> {
            val roles = sortedMapOf<Int, ImexRole>()
            for ((phys, role) in parseImexActiveTools(activeTools)) roles[phys] = role
            val primary = imexPrimaryToolForMode(activeTools)
            if (primary >= 0 && roles.containsKey(primary)) roles[primary] = ImexRole.PRIMARY
            return roles
        }

        /**
         * active_tools_string(): "idx:letter" of every tool that takes part, in
         * the order of the tools, off-grid ones kept.
         */
        fun activeToolsString(roles: Map<Int, ImexRole>): String =
            roles.toSortedMap().entries.joinToString(",") { (index, role) -> "$index:${role.letter}" }
    }

    /** add_row() of a row the config holds: a name it lacks generated, and tool 1 Primary when no tool is assigned. */
    private fun withRow(name: String, activeTools: String, gcode: String, primary: Boolean): ImexModesTable {
        val shownName = when {
            primary -> Imex.PRIMARY
            name.isEmpty() -> uniqueModeName(emptyList())
            else -> name
        }
        val roles = rolesForMode(activeTools).ifEmpty { sortedMapOf(0 to ImexRole.PRIMARY) }
        return copy(rows = rows + ImexModeRow(shownName, roles, gcode, primary, origName = shownName))
    }
}

/** The modes table of the selected printer preset as it was saved, which a row's reset goes back to. */
data class ImexSavedModes(val names: List<String>, val tools: List<String>, val gcodes: List<String>)
