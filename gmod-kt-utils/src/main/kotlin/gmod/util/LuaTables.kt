package gmod.util

import gmod.ILua
import gmod.LuaType

/**
 * Pushes a dense Lua array. [pushValue] must preserve existing stack slots
 * and push one non-nil value per element.
 */
fun <T> ILua.pushList(values: List<T>, pushValue: ILua.(T) -> Unit) {
    pushEncodedTable { table ->
        values.forEachIndexed { index, value ->
            pushNumber(index.toDouble() + 1)
            setEncodedEntry(table) { pushValue(value) }
        }
    }
}

/**
 * Pushes a Lua table with UTF-8 keys. [pushValue] must preserve existing stack slots
 * and push one non-nil value per entry.
 */
fun <T> ILua.pushStringMap(values: Map<String, T>, pushValue: ILua.(T) -> Unit) {
    pushEncodedTable { table ->
        for ((key, value) in values) {
            pushBytes(key.encodeToByteArray(throwOnInvalidSequence = true))
            setEncodedEntry(table) { pushValue(value) }
        }
    }
}

/**
 * Reads a dense, one-based array in index order. [readValue] must preserve existing stack slots
 * and leave the source table unmodified.
 */
fun <T> ILua.readList(index: Int, readValue: ILua.(Int) -> T): List<T> = withStack {
    val table = checkedTableIndex(index)
    var size = 0
    var maxIndex = 0
    forEachRawEntry(table) { key, _ ->
        checkType(key, LuaType.NUMBER)
        val number = getNumber(key).toLuaIntOrNull()
        if (number == null || number <= 0) throwError("Expected a positive integer Lua array index")
        maxIndex = maxOf(maxIndex, number)
        size++
    }
    if (maxIndex != size) throwError("Expected a dense Lua array")
    List(size) { offset ->
        withStack {
            pushNumber(offset.toDouble() + 1)
            rawGet(table)
            readValue(top)
        }
    }
}

/**
 * Reads a table with UTF-8 string keys. [readValue] must preserve existing stack slots
 * and leave the source table unmodified.
 */
fun <T> ILua.readStringMap(index: Int, readValue: ILua.(Int) -> T): Map<String, T> = withStack {
    val table = checkedTableIndex(index)
    val entries = linkedMapOf<String, T>()
    forEachRawEntry(table) { key, value ->
        checkType(key, LuaType.STRING)
        val string = getBytes(key).decodeToString(throwOnInvalidSequence = true)
        entries[string] = withStack { readValue(value) }
    }
    entries
}

private fun ILua.checkedTableIndex(index: Int): Int {
    checkType(index, LuaType.TABLE)
    return if (index > 0) index else top + index + 1
}

private inline fun ILua.forEachRawEntry(table: Int, read: (key: Int, value: Int) -> Unit) {
    pushNil()
    while (next(table)) {
        val value = top
        read(value - 1, value)
        pop()
    }
}

private inline fun ILua.pushEncodedTable(writeEntries: (table: Int) -> Unit) {
    val initialTop = top
    try {
        createTable()
        writeEntries(top)
    } catch (error: Throwable) {
        setTop(initialTop)
        throw error
    }
}

private inline fun ILua.setEncodedEntry(table: Int, pushValue: () -> Unit) {
    pushValue()
    check(top == table + 2) { "Expected one encoded Lua table value" }
    if (isType(-1, LuaType.NIL)) throwError("Expected a non-nil Lua table value")
    rawSet(table)
}
