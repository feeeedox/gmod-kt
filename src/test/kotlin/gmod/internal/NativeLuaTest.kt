package gmod.internal

import gmod.LuaException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NativeLuaTest {
    @Test
    fun writesAndReadsATableField() = withLua {
        createTable()
        pushNumber(10.0)
        setField(-2, "level")
        assertEquals(1, top)

        getField(1, "level")
        assertEquals(10.0, getNumber())
        pop()
        assertEquals(1, top)
    }

    @Test
    fun rejectsTableWriteWithoutATableSlot() = withLua {
        pushNumber(10.0)

        assertFailsWith<IllegalArgumentException> { setField(-1, "level") }
        assertEquals(1, top)
        assertEquals(10.0, getNumber())
    }

    @Test
    fun expiredViewRejectsStackAccess() = withLua {
        invalidate()
        assertFailsWith<IllegalStateException> { top }
    }

    @Test
    fun identifiesArgumentFailuresSeparatelyFromLuaCallFailures() = withLua {
        val invalidArgument: LuaException = assertFailsWith<LuaArgumentException> {
            argError(1, "amount", "expected an integer")
        }
        assertEquals("Bad argument #1 (amount): expected an integer", invalidArgument.message)
    }

    private fun withLua(action: NativeLua.() -> Unit) {
        val lua = NativeLua(TableStack(), 1L, Scope(javaClass.classLoader), mutableMapOf(), false)
        try {
            lua.action()
        } finally {
            lua.invalidate()
        }
    }
}

private class TableStack : LuaAccess {
    private class Table {
        val fields = mutableMapOf<String, Any?>()
    }

    private val stack = mutableListOf<Any?>()

    override fun top(lua: Long): Int = stack.size

    override fun createTable(lua: Long) {
        stack.add(Table())
    }

    override fun getField(lua: Long, index: Int, name: ByteArray): Boolean {
        val table = stack[index - 1] as Table
        stack.add(table.fields[name.decodeToString()])
        return true
    }

    override fun setField(lua: Long, index: Int, name: ByteArray) {
        val table = stack[index - 1] as Table
        table.fields[name.decodeToString()] = stack.removeAt(stack.lastIndex)
    }

    override fun pop(lua: Long, count: Int): Boolean {
        repeat(count) { stack.removeAt(stack.lastIndex) }
        return true
    }

    override fun pushNumber(lua: Long, value: Double) {
        stack.add(value)
    }

    override fun getNumber(lua: Long, index: Int): Double =
        stack[if (index > 0) index - 1 else stack.size + index] as Double

    override fun pushNil(lua: Long): Unit = unsupported()
    override fun pushString(lua: Long, value: ByteArray): Unit = unsupported()
    override fun getString(lua: Long, index: Int): ByteArray = unsupported()
    override fun pushSpecial(lua: Long, value: Int): Unit = unsupported()
    override fun call(lua: Long, args: Int, results: Int): Int = unsupported()
    override fun register(lua: Long, name: ByteArray): Int = unsupported()
    override fun unregister(lua: Long, name: ByteArray, id: Int): Unit = unsupported()
}
