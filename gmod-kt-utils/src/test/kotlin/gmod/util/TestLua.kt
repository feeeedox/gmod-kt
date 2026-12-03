package gmod.util

import gmod.ILua
import gmod.LuaCallback
import gmod.LuaException
import gmod.LuaFunction
import gmod.LuaReference
import gmod.LuaType
import gmod.Special
import java.lang.reflect.Proxy

/** In-memory stack for exercising the helpers through the public ILua interface. */
internal class TestLua : ILua by unsupportedLua() {
    private class Table(val entries: MutableMap<Any, Any> = linkedMapOf())
    private class Function(var callback: LuaCallback?)

    private var stack = mutableListOf<Any?>()
    private val globals = Table()
    private val functions = mutableMapOf<LuaFunction, Function>()
    private val references = mutableMapOf<LuaReference, Any>()
    private var nextFunction = 1

    val liveFunctions: Int get() = functions.size
    val liveReferences: Int get() = references.size
    var functionLimit = Int.MAX_VALUE

    override val top: Int get() = stack.size

    override fun push(index: Int) { stack.add(value(index)) }
    override fun pop(count: Int) { repeat(count) { stack.removeLast() } }
    override fun remove(index: Int) { stack.removeAt(position(index)) }

    override fun setTop(index: Int) {
        require(index >= 0)
        if (top > index) pop(top - index)
        while (top < index) pushNil()
    }

    override fun getType(index: Int): Int {
        val offset = position(index)
        if (offset !in stack.indices) return LuaType.NONE.id
        return when (stack[offset]) {
            null -> LuaType.NIL
            is Boolean -> LuaType.BOOL
            is Double -> LuaType.NUMBER
            is String -> LuaType.STRING
            is Table -> LuaType.TABLE
            is Function -> LuaType.FUNCTION
            else -> error("Unsupported test value")
        }.id
    }

    override fun isType(index: Int, type: Int): Boolean = getType(index) == type
    override fun isType(index: Int, type: LuaType): Boolean = isType(index, type.id)
    override fun checkType(index: Int, type: LuaType) = checkType(index, type.id)

    override fun checkType(index: Int, type: Int) {
        if (!isType(index, type)) throwError("Unexpected type at index $index")
    }

    override fun pushNil() { stack.add(null) }
    override fun pushBool(value: Boolean) { stack.add(value) }
    override fun pushNumber(value: Double) { stack.add(value) }
    override fun pushString(value: String) { stack.add(value) }
    override fun pushBytes(value: ByteArray) = pushString(value.decodeToString())
    override fun getBool(index: Int): Boolean = value(index) as Boolean
    override fun getNumber(index: Int): Double = value(index) as Double
    override fun getString(index: Int): String = value(index) as String
    override fun getBytes(index: Int): ByteArray = getString(index).encodeToByteArray()
    override fun createTable() { stack.add(Table()) }
    override fun pushSpecial(special: Special) {
        check(special == Special.GLOB)
        stack.add(globals)
    }

    override fun getField(index: Int, name: String) {
        stack.add(table(index).entries[name])
    }

    override fun rawGet(index: Int) {
        val table = table(index)
        stack.add(table.entries[stack.removeLast()])
    }

    override fun rawSet(index: Int) {
        val table = table(index)
        val value = stack.removeLast()
        val key = checkNotNull(stack.removeLast())
        if (value == null) table.entries.remove(key)
        else table.entries[key] = value
    }

    override fun next(index: Int): Boolean {
        val entries = table(index).entries
        val previous = stack.removeLast()
        val keys = entries.keys.toList()
        val next = if (previous == null) 0 else keys.indexOf(previous) + 1
        if (next == keys.size) return false
        val key = keys[next]
        stack.add(key)
        stack.add(entries.getValue(key))
        return true
    }

    override fun rawEqual(a: Int, b: Int): Boolean = value(a) == value(b)

    override fun call(args: Int, results: Int) {
        val firstArg = top - args
        val caller = stack
        val function = caller[firstArg - 1] as Function
        stack = caller.subList(firstArg, caller.size).toMutableList()
        caller.subList(firstArg - 1, caller.size).clear()
        try {
            val callback = function.callback ?: throwError("Released Lua function")
            val count = callback()
            val returned = stack.takeLast(count)
            if (results == ILua.MULTRET) caller.addAll(returned)
            else repeat(results) { caller.add(returned.getOrNull(it)) }
        } finally {
            stack = caller
        }
    }

    override fun pushCFunction(callback: LuaCallback): LuaFunction {
        check(liveFunctions < functionLimit) { "Test closure limit reached" }
        val handle = functionConstructor.newInstance(nextFunction++)
        val function = Function(callback)
        stack.add(function)
        functions[handle] = function
        return handle
    }

    override fun pushCFunction(name: String, callback: LuaCallback): LuaFunction = pushCFunction(callback)

    override fun releaseFunction(function: LuaFunction) {
        functions.remove(function)!!.callback = null
    }

    override fun referenceCreate(): LuaReference {
        val handle = referenceConstructor.newInstance()
        references[handle] = checkNotNull(stack.removeLast())
        return handle
    }

    override fun referencePush(reference: LuaReference) { stack.add(references.getValue(reference)) }
    override fun referenceFree(reference: LuaReference) { check(references.remove(reference) != null) }
    override fun throwError(message: String): Nothing = throw LuaException(message)
    override fun argError(argument: Int, message: String): Nothing = throwError("Bad argument #$argument: $message")
    override fun argError(argument: Int, name: String, message: String): Nothing =
        throwError("Bad argument #$argument ($name): $message")

    fun library(name: String, vararg functions: Pair<String, LuaCallback>) {
        val table = Table()
        for ((key, callback) in functions) table.entries[key] = Function(callback)
        globals.entries[name] = table
    }

    fun getGlobal(name: String) { stack.add(globals.entries[name]) }

    fun setGlobal(name: String) {
        val value = stack.removeLast()
        if (value == null) globals.entries.remove(name)
        else globals.entries[name] = value
    }

    fun saveFunction(index: Int): () -> Unit {
        val function = value(index) as Function
        return {
            stack.add(function)
            call(0)
        }
    }

    private fun position(index: Int): Int = if (index >= 0) index - 1 else top + index
    private fun value(index: Int): Any? = stack[position(index)]
    private fun table(index: Int): Table = value(index) as Table

    private companion object {
        val functionConstructor = LuaFunction::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
        val referenceConstructor = LuaReference::class.java.getDeclaredConstructor().apply { isAccessible = true }
    }
}

private fun unsupportedLua(): ILua = Proxy.newProxyInstance(
    ILua::class.java.classLoader,
    arrayOf(ILua::class.java),
) { _, method, _ -> error("Unexpected Lua operation: ${method.name}") } as ILua
