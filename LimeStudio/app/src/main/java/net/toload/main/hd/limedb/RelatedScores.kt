package net.toload.main.hd.limedb

/** 依上游 RelatedImport、RelatedPlaces 的規則，一次只處理相同前詞的一組，避免整份字庫常駐記憶體。 */
internal object RelatedScores {
    data class Row(val first: String, val second: String, val learned: Long, val base: Int)

    private class Edit(val row: Row, old: List<Int>, val current: Int?) {
        val supplied = old.toSet() + listOfNotNull(current)
        val lowered = old.isNotEmpty() && row.base < old.min()
        val lowest = if (old.isEmpty()) 1 else 0
        var number = row.base
        var limit = Int.MAX_VALUE
    }

    /** 三個來源的前詞都按 SQLite 的 UTF-8 二進位順序排列。 */
    fun merge(old: Sequence<Row>, supplied: Sequence<Row>, released: Sequence<Row>): Sequence<Row> = sequence {
        val present = old.iterator()
        val incoming = supplied.iterator()
        val history = released.iterator()
        var a = present.nextOrNull()
        var b = incoming.nextOrNull()
        var c = history.nextOrNull()
        while (a != null || b != null) {
            val first = when {
                a == null -> b!!.first
                b == null || compare(a.first, b.first) < 0 -> a.first
                else -> b.first
            }
            val previous = mutableListOf<Row>()
            val next = mutableListOf<Row>()
            val known = mutableListOf<Row>()
            while (a?.first == first) {
                previous.add(a)
                a = present.nextOrNull()
            }
            while (b?.first == first) {
                next.add(b)
                b = incoming.nextOrNull()
            }
            while (c != null && compare(c.first, first) <= 0) {
                if (c.first == first) known.add(c)
                c = history.nextOrNull()
            }
            yieldAll(mergeGroup(previous, next, known))
        }
    }

    private fun Iterator<Row>.nextOrNull() = if (hasNext()) next() else null

    // UTF-16 的代理對與 SQLite 對延伸漢字的排序不同，須依碼位逐一比較。
    private fun compare(a: String, b: String): Int {
        var i = 0
        while (i < a.length && i < b.length) {
            val cp = a.codePointAt(i)
            val diff = cp - b.codePointAt(i)
            if (diff != 0) return diff
            i += Character.charCount(cp)
        }
        return a.length - b.length
    }

    private fun mergeGroup(old: List<Row>, supplied: List<Row>, released: List<Row>): List<Row> {
        if (old.isEmpty()) return supplied
        val history = released.groupBy({ it.second }, { it.base })
        val incoming = supplied.associateBy { it.second }.toMutableMap()
        val edits = mutableListOf<Edit>()
        val extra = mutableListOf<Row>()
        val previous = mutableListOf<Int>()
        val original = old.groupBy { it.second }
        for ((word, rows) in original) {
            val learned = rows.maxOf { it.learned }
            val current = incoming[word]
            val known = history[word].orEmpty()
            val custom = rows.filter { it.base != current?.base && it.base !in known }.maxByOrNull { it.base }
            val releasedBefore = known.filter { it != current?.base }
            if (custom != null && custom.base > 0) {
                previous.add(custom.base)
                edits.add(Edit(custom.copy(learned = learned), releasedBefore, current?.base))
                incoming.remove(word)
                continue
            }
            previous.addAll(rows.map { it.base })
            // 曾經發布的詞被手動歸零時，不能用新分數蓋掉。純學習詞的零分則沿用新字庫分數。
            if (current != null && !(custom != null && releasedBefore.isNotEmpty())) {
                incoming[word] = current.copy(learned = maxOf(learned, current.learned))
            } else if (custom != null || learned > 0) {
                incoming.remove(word)
                extra.addAll(rows.map { it.copy(learned = learned) })
            }
        }
        if (edits.isNotEmpty() && incoming.any { (word, row) -> original[word]?.any { it.base == row.base } != true }) {
            place(edits.sortedByDescending { it.row.base }, previous, incoming.values.map { it.base }, extra.map { it.base })
        }
        return incoming.values + extra + edits.map { it.row.copy(base = it.number) }
    }

    /** DIME 與舊表的分數尺度不同，保留調高時距榜首、調低時距榜尾的相對位置。 */
    private fun place(edits: List<Edit>, old: List<Int>, table: List<Int>, others: List<Int>) {
        val order = table.sortedDescending().toMutableList()
        val taken = (table + others).toMutableSet()
        var upper = Int.MAX_VALUE
        for ((i, edit) in edits.withIndex()) {
            val value = edit.row.base
            val behind = old.count { it < value } - edits.count { it.row.base < value }
            val position = if (edit.lowered) (order.size - behind).coerceIn(0, order.size)
                           else minOf(old.count { it > value }, order.size)
            val space = edits.size - i
            var score = when {
                table.isEmpty() -> value
                position == 0 -> order.first() + space
                position == order.size -> order.last() - 1
                else -> order[position] + (order[position - 1] - order[position] - 1).coerceIn(0, space)
            }
            if (edit.lowered && edit.current != null) {
                score = minOf(score, edit.current)
                upper = minOf(upper, edit.current)
            }
            if (i > 0) {
                val last = edits[i - 1]
                score = minOf(score, if (last.row.base == value) last.number else last.number - 1)
            }
            edit.number = maxOf(0, score)
            order.add(order.count { it > edit.number }, edit.number)
            if (upper != Int.MAX_VALUE) {
                var limit = upper
                while (limit >= edit.lowest && !edit.free(limit, taken)) limit--
                edit.limit = if (limit < edit.lowest) -1 else limit
                if (edit.limit >= 0) upper = maxOf(0, limit - 1)
            }
        }

        var floor = -1
        for (edit in edits.asReversed()) {
            var score = edit.nearest(floor, edit.limit, table, taken)
            if (score < 0 && edit.lowered) score = edit.nearest(-1, edit.limit, table, taken)
            if (score < 0) score = edit.nearest(floor, Int.MAX_VALUE, table, taken)
            edit.number = score
            taken.add(score)
            floor = maxOf(floor, score)
        }
    }

    private fun Edit.free(value: Int, taken: Set<Int>) =
        value !in supplied && (value == 0 || value !in taken)

    private fun Edit.nearest(floor: Int, limit: Int, table: List<Int>, taken: Set<Int>): Int {
        if (limit < 0) return -1
        if ((limit == 0 || number == 0) && lowest == 0) return 0
        val low = maxOf(floor + 1, lowest)
        if (limit < low) return -1
        val start = number.coerceIn(low, limit)
        if (free(start, taken)) return start
        val above = table.filter { it > number }.minOrNull() ?: Int.MAX_VALUE
        val below = table.filter { it <= number }.maxOrNull() ?: -1
        var up = start
        var down = start
        while (up < limit && !free(up, taken)) up++
        while (down > low && !free(down, taken)) down--
        if (!free(up, taken)) up = -1
        if (!free(down, taken)) down = -1
        if (up < 0 || down < 0) return maxOf(up, down)
        if (lowered && down > below) return down
        if (up < above) return up
        if (down > below) return down
        return if (up - start < start - down || (!lowered && up - start == start - down)) up else down
    }
}
