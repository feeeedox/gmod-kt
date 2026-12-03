package gmod.util

import gmod.LuaException
import gmod.LuaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class LuaUtilsTest {
    @Test
    fun exportsFunctionsAndClosesTable(): Unit = with(TestLua()) {
        pushString("keep")
        val export = exportTable("Example") {
            function("double") {
                pushNumber(requireInt(1).toDouble() * 2)
                1
            }
        }
        assertEquals(1, top)
        val result = callLibrary("Example", "double", 1, 1, { pushNumber(21.0) }) { getNumber(it) }
        assertEquals(42.0, result)
        getGlobal("Example")
        getField(-1, "double")
        val copy = saveFunction(-1)
        pop(2)

        export.close(this)
        export.close(this)
        assertEquals("keep", getString())
        getGlobal("Example")
        assertTrue(isType(-1, LuaType.NIL))
        assertEquals(0, liveReferences)
        assertEquals(0, liveFunctions)
        assertFailsWith<LuaException> { copy() }
    }

    @Test
    fun exportRejectsCollisionsAndPreservesReplacement(): Unit = with(TestLua()) {
        val export = exportTable("Example") {}
        assertFailsWith<IllegalStateException> { exportTable("Example") {} }

        pushBool(false)
        setGlobal("Example")
        export.close(this)
        assertEquals(0, top)
        getGlobal("Example")
        assertFalse(getBool())
        assertFailsWith<IllegalStateException> { exportTable("Example") {} }
    }

    @Test
    fun failedExportReleasesAllocatedFunctions(): Unit = with(TestLua()) {
        functionLimit = 1
        assertFailsWith<IllegalStateException> {
            exportTable("Example") {
                function("one") { 0 }
                function("two") { 0 }
            }
        }
        assertEquals(0, top)
        assertEquals(0, liveFunctions)
        assertEquals(0, liveReferences)
        assertFailsWith<IllegalArgumentException> {
            exportTable("Example") {
                function("one") { 0 }
                function("one") { 0 }
            }
        }
        getGlobal("Example")
        assertTrue(isType(-1, LuaType.NIL))
    }

    @Test
    fun restoresTheStackAfterScopeAndCallFailures(): Unit = with(TestLua()) {
        pushString("keep")
        library("sample", "fail" to { throwError("failed") }, "ok" to {
            pushString("result")
            1
        })
        assertFailsWith<IllegalStateException> {
            withStack {
                pushNil()
                error("failed")
            }
        }
        assertFailsWith<LuaException> { callLibrary("sample", "fail", 0, 0) {} }
        assertFailsWith<IllegalStateException> { callLibrary("sample", "ok", 1, 1) {} }
        assertFailsWith<IllegalStateException> {
            callLibrary("sample", "ok", 0, 1) { error("decode failed") }
        }
        assertEquals(1, top)
        assertEquals("keep", getString())
    }

    @Test
    fun readsOnlyExactIntegers(): Unit = with(TestLua()) {
        for (value in listOf(Int.MIN_VALUE, -1, 0, 1, Int.MAX_VALUE)) {
            pushNumber(value.toDouble())
            assertEquals(value, requireInt(1))
            pop()
        }
        for (value in listOf(1.5, Double.NaN, Double.POSITIVE_INFINITY, Int.MAX_VALUE + 1.0, Int.MIN_VALUE - 1.0)) {
            pushNumber(value)
            assertFailsWith<LuaException> { requireInt(1) }
            pop()
        }
        pushString("1")
        assertFailsWith<LuaException> { requireInt(1) }
    }

    @Test
    fun readsOptionalArgumentsStrictly(): Unit = with(TestLua()) {
        assertNull(optionalString(1))
        assertNull(optionalBoolean(1))
        pushNil()
        pushBool(false)
        pushString("")
        assertNull(optionalString(1))
        assertNull(optionalBoolean(1))
        assertEquals(false, optionalBoolean(2))
        assertEquals("", optionalString(3))
        assertFailsWith<LuaException> { optionalString(2) }
        assertFailsWith<LuaException> { optionalBoolean(3) }
    }

    @Test
    fun describesInvalidArgumentsWithoutDumpingStringValues(): Unit = with(TestLua()) {
        pushNumber(2.5)
        pushString("private value")
        val numberError = assertFailsWith<LuaException> { requireInt(1, name = "amount") }
        val typeError = assertFailsWith<LuaException> { optionalBoolean(2, name = "enabled") }
        assertEquals("Bad argument #1 (amount): expected a 32-bit integer, got 2.5", numberError.message)
        assertEquals("Bad argument #2 (enabled): expected boolean, got string", typeError.message)
    }

    @Test
    fun roundTripsListsAndMaps(): Unit = with(TestLua()) {
        val list = listOf("Crowbar", "Pistol")
        pushList(list) { pushString(it) }
        assertEquals(list, readList(-1) { getString(it) })
        val map = mapOf("β" to 7, "alpha" to 12)
        pushStringMap(map) { pushNumber(it.toDouble()) }
        assertEquals(map, readStringMap(-1) { getNumber(it).toInt() })
        assertEquals(list, readList(1) { getString(it) })
        assertEquals(2, top)
    }

    @Test
    fun rejectsSparseListsAndRestoresStackOnCodecError(): Unit = with(TestLua()) {
        pushList(listOf(1, 2)) { pushNumber(it.toDouble()) }
        assertFailsWith<IllegalStateException> { readList(-1) { error("decode failed") } }
        assertFailsWith<LuaException> { pushList(listOf(null)) { pushNil() } }
        assertFailsWith<IllegalStateException> { pushStringMap(mapOf("key" to 1)) {} }
        assertEquals(1, top)
        pushNumber(1.0)
        pushNil()
        rawSet(1)
        assertFailsWith<LuaException> { readList(1) { getNumber(it) } }
        assertEquals(1, top)
    }

    @Test
    fun managesHooksAndTimersAcrossLoads(): Unit = with(TestLua()) {
        val hooks = mutableMapOf<String, () -> Unit>()
        val timers = mutableMapOf<String, () -> Unit>()
        library("hook", "Add" to {
            assertEquals("Think", getString(1))
            hooks[getString(2)] = saveFunction(3)
            0
        }, "Remove" to {
            assertEquals("Think", getString(1))
            check(hooks.remove(getString(2)) != null)
            0
        })
        library("timer", "Create" to {
            assertEquals(0.125, getNumber(2))
            assertEquals(0.0, getNumber(3))
            timers[getString(1)] = saveFunction(4)
            0
        }, "Remove" to {
            check(timers.remove(getString(1)) != null)
            0
        })

        var ticks = 0
        val ids = mutableSetOf<String>()
        repeat(2) {
            val registrations = LuaRegistrations("Example")
            registrations.hook(this, "Think", "main") { 0 }
            registrations.every(this, "main", 125.milliseconds) { ticks++ }
            assertFailsWith<IllegalStateException> { registrations.hook(this, "Think", "main") { 0 } }
            assertTrue(ids.add(hooks.keys.single()))
            assertTrue(ids.add(timers.keys.single()))
            repeat(2) { timers.values.single()() }
            registrations.close(this)
            registrations.close(this)
            assertTrue(hooks.isEmpty())
            assertTrue(timers.isEmpty())
            assertEquals(0, liveFunctions)
            assertEquals(0, top)
        }
        assertEquals(4, ticks)
    }

    @Test
    fun releasesOneShotClosureEvenIfCallbackThrows(): Unit = with(TestLua()) {
        var fire: (() -> Unit)? = null
        library("timer", "Create" to {
            assertEquals(1.0, getNumber(3))
            fire = saveFunction(4)
            0
        })
        val registrations = LuaRegistrations("Example")
        assertFailsWith<IllegalArgumentException> { registrations.after(this, "later", Duration.INFINITE) {} }
        registrations.after(this, "later", Duration.ZERO) { error("timer callback failed") }
        assertFailsWith<IllegalStateException> { checkNotNull(fire)() }
        assertEquals(0, liveFunctions)
        registrations.after(this, "later", Duration.ZERO) {}
        checkNotNull(fire)()
        assertEquals(0, liveFunctions)
        registrations.close(this)
    }

    @Test
    fun cleansUpFailedRegistrationAndContinuesAfterRemovalErrors(): Unit = with(TestLua()) {
        var removals = 0
        var installFails = true
        library("timer", "Create" to {
            if (installFails) throwError("create failed")
            0
        }, "Remove" to {
            removals++
            throwError("remove failed")
        })
        val registrations = LuaRegistrations("Example")
        val failure = assertFailsWith<LuaException> { registrations.after(this, "later", Duration.ZERO) {} }
        assertEquals("create failed", failure.message)
        assertEquals("remove failed", failure.suppressed.single().message)
        assertEquals(0, liveFunctions)
        installFails = false
        registrations.after(this, "later", Duration.ZERO) {}
        registrations.every(this, "repeat", Duration.ZERO) {}
        assertFailsWith<LuaException> { registrations.close(this) }
        assertEquals(3, removals)
        assertEquals(0, liveFunctions)
        assertEquals(0, top)
    }
}
