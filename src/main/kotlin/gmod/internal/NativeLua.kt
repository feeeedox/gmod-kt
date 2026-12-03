package gmod.internal

import gmod.*

/**
 * The native Lua implementation of [ILua].
 */
internal class NativeLua(
    private val access: LuaAccess,
    private val address: Long,
    private val scope: Scope,
    private val callbacks: MutableMap<Int, Callback>,
    private val registrationAllowed: Boolean,
    private val stackFloor: Int = 0,
    private val callbackId: Int = 0
) : ILua {

    private companion object {
        val current = ThreadLocal<NativeLua>()
    }

    private var active = true
    private val owner = Thread.currentThread()
    private val startTop = access.top(address)
    private val previous = current.get()

    internal var callbackActor: String? = null
        private set

    init {
        current.set(this)
    }

    internal fun invalidate() {
        if (!active) return

        active = false
        if (current.get() === this) {
            if (previous == null) current.remove()
            else current.set(previous)
        }
    }

    private fun lua(): Long {
        check(Thread.currentThread() === owner && active && current.get() === this) {
            "Lua context expired, suspended by a nested call or on the wrong thread"
        }
        return address
    }

    private fun room(count: Int = 1) {
        require(count in 0..128 && top.toLong() + count <= startTop.toLong() + 128) {
            "Lua stack growth exceeds 128 slots in one invocation"
        }
    }

    private fun canConsume(count: Int) {
        require(count >= 0 && count <= top - stackFloor) {
            "Invalid count or protected stack slot"
        }
    }

    private fun absolute(index: Int): Int {
        val size = top
        require(index != 0 && index in -size..size) { "Invalid Lua stack index: $index" }
        return if (index > 0) index else size + index + 1
    }

    private fun mutableIndex(index: Int): Int {
        val position = absolute(index)
        require(position > stackFloor) { "Cannot modify a protected stack slot" }
        return position
    }

    private fun operands(index: Int, count: Int): Int {
        canConsume(count)
        val position = absolute(index)
        require(position <= top - count) { "Missing table or operands" }
        return position
    }

    private fun canAllocate(size: Int) {
        lua()
        check(registrationAllowed || (callbackId != 0 && scope.callable)) {
            "Lua resources may only be created during load or a callback"
        }
        check(size < 1024) { "Module resource limit reached (1024)" }
    }

    override val top: Int
        get() = access.top(lua())

    override fun push(index: Int) {
        room()
        access.push(lua(), absolute(index))
    }

    override fun pop(count: Int) {
        canConsume(count)
        check(access.pop(lua(), count)) { "Invalid pop count" }
    }

    override fun insert(index: Int) {
        canConsume(1)
        access.insert(lua(), mutableIndex(index))
    }

    override fun remove(index: Int) {
        access.remove(lua(), mutableIndex(index))
    }

    override fun setTop(index: Int) {
        val current = top
        val target = if (index < 0) current.toLong() + index + 1 else index.toLong()

        require(target >= stackFloor && target <= startTop.toLong() + 128) {
            "Invalid target stack size"
        }

        if (target < current) {
            pop(current - target.toInt())
        } else {
            repeat(target.toInt() - current) { pushNil() }
        }
    }

    override fun getType(index: Int): Int = access.getType(lua(), index)

    override fun getTypeName(type: Int): String? = access.getTypeName(lua(), type)

    override fun checkType(index: Int, type: Int) {
        if (!isType(index, type)) {
            throw LuaException("Expected ${getTypeName(type) ?: type} at stack index $index")
        }
    }

    override fun pushNil() {
        room()
        access.pushNil(lua())
    }

    override fun pushBool(value: Boolean) {
        room()
        access.pushBool(lua(), value)
    }

    override fun getBool(index: Int): Boolean = access.getBool(lua(), index)

    override fun pushNumber(value: Double) {
        room()
        access.pushNumber(lua(), value)
    }

    override fun getNumber(index: Int): Double = access.getNumber(lua(), index)

    override fun pushString(value: String) = pushBytes(value.encodeToByteArray())

    override fun getString(index: Int): String = getBytes(index).decodeToString()

    override fun pushBytes(value: ByteArray) {
        room()
        access.pushString(lua(), value)
    }

    override fun getBytes(index: Int): ByteArray =
        requireNotNull(access.getString(lua(), index)) { "Expected string at $index" }

    override fun pushVector(value: LuaVector) {
        room()
        access.pushVector(lua(), value.x, value.y, value.z)
    }

    override fun getVector(index: Int): LuaVector {
        val (x, y, z) = access.getVector(lua(), index)
        return LuaVector(x, y, z)
    }

    override fun pushAngle(value: LuaAngle) {
        room()
        access.pushAngle(lua(), value.pitch, value.yaw, value.roll)
    }

    override fun getAngle(index: Int): LuaAngle {
        val (pitch, yaw, roll) = access.getAngle(lua(), index)
        return LuaAngle(pitch, yaw, roll)
    }

    override fun objLen(index: Int): Int = access.objLen(lua(), index)

    override fun createTable() {
        room()
        access.createTable(lua())
    }

    override fun getTable(index: Int) {
        access.getTable(lua(), operands(index, 1))
    }

    override fun setTable(index: Int) {
        access.setTable(lua(), operands(index, 2))
    }

    override fun getField(index: Int, name: String) {
        room()
        check(access.getField(lua(), absolute(index), name.encodeToByteArray())) {
            "Could not get field '$name'"
        }
    }

    override fun setField(index: Int, name: String) {
        access.setField(lua(), operands(index, 1), name.encodeToByteArray())
    }

    override fun rawGet(index: Int) {
        access.rawGet(lua(), operands(index, 1))
    }

    override fun rawSet(index: Int) {
        access.rawSet(lua(), operands(index, 2))
    }

    override fun next(index: Int): Boolean {
        room()
        return access.next(lua(), operands(index, 1))
    }

    override fun equal(a: Int, b: Int): Boolean = access.equal(lua(), a, b)

    override fun rawEqual(a: Int, b: Int): Boolean = access.rawEqual(lua(), a, b)

    override fun getMetaTable(index: Int): Boolean {
        room()
        return access.getMetaTable(lua(), index)
    }

    override fun setMetaTable(index: Int) {
        access.setMetaTable(lua(), operands(index, 1))
    }

    override fun createMetaTable(name: String): Int {
        canAllocate(scope.types.size)
        require(name.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) { "Invalid metatable name" }
        room()
        val type = access.createMetaTable(lua(), "gmod.kt.${scope.id}.$name".encodeToByteArray())

        check(type >= 0) { "Cannot create metatable" }
        scope.types += type
        return type
    }

    override fun pushMetaTable(type: Int): Boolean {
        room()
        require(type in 0..LuaType.SURFACE_INFO.id || type in scope.types) { "Unknown metatable type" }
        return access.pushMetaTable(lua(), type)
    }

    override fun pushSpecial(special: Special) {
        room()
        access.pushSpecial(lua(), special.value)
    }

    override fun pCall(args: Int, results: Int, errorFunction: Int): Int {
        val size = top
        require(args >= 0 && args < size - stackFloor) { "Invalid Lua argument count" }
        require(results in ILua.MULTRET..128) { "Invalid Lua result count" }

        if (results >= 0) {
            require(size.toLong() - args - 1 + results <= startTop.toLong() + 128) {
                "Too many Lua results"
            }
        }

        val handler = if (errorFunction == 0) 0 else absolute(errorFunction)
        require(handler == 0 || handler < size - args) { "Invalid error handler position" }

        val status = if (handler == 0) access.call(lua(), args, results)
        else access.pCall(lua(), args, results, handler)

        check(status >= 0) { "Invalid Lua call" }
        room(0)
        return status
    }

    override fun call(args: Int, results: Int) {
        if (pCall(args, results) != 0) {
            val message = access.getString(lua(), -1)?.decodeToString() ?: "Lua call failed"
            pop()
            throw LuaException(message)
        }
    }

    override fun register(name: String, callback: LuaCallback) {
        check(registrationAllowed) { "Only register Lua globals during load()" }
        canAllocate(scope.registrations.size)
        require(name.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) { "Invalid Lua global name" }

        val id = access.register(lua(), name.encodeToByteArray())
        check(id > 0) { "Lua global '$name' already exists or registration failed" }

        scope.registrations[id] = name
        callbacks[id] = Callback(scope, callback, name)
    }

    override fun pushCFunction(callback: LuaCallback): LuaFunction = pushCClosure(0, callback)

    override fun pushCClosure(upvalues: Int, callback: LuaCallback): LuaFunction =
        pushManagedClosure(upvalues, null, callback)

    override fun pushCClosure(upvalues: Int, name: String, callback: LuaCallback): LuaFunction =
        pushManagedClosure(upvalues, name, callback)

    private fun pushManagedClosure(upvalues: Int, name: String?, callback: LuaCallback): LuaFunction {
        canAllocate(scope.registrations.size)
        canConsume(upvalues)
        require(upvalues <= 59) { "Too many upvalues" }
        room()

        val id = access.pushClosure(lua(), upvalues)
        check(id > 0) { "Could not create closure" }

        scope.registrations[id] = null
        callbacks[id] = Callback(scope, callback, name)
        return LuaFunction(id)
    }

    override fun pushUpvalue(index: Int) {
        room()
        check(callbackId != 0) { "Not running inside a callback" }
        access.pushUpvalue(lua(), callbackId, index)
    }

    override fun releaseFunction(function: LuaFunction) {
        val id = function.id
        lua()

        check(scope.registrations.containsKey(id) && scope.registrations[id] == null) {
            "Not a live closure owned by this module"
        }

        access.releaseFunction(lua(), id)
        scope.registrations.remove(id)
        callbacks.remove(id)
    }

    override fun isCFunction(index: Int): Boolean = access.isCFunction(lua(), index)

    override fun getCFunction(index: Int): LuaReference? {
        if (!isCFunction(index)) return null

        push(index)

        return try {
            referenceCreate()
        } catch (e: Throwable) {
            pop()
            throw e
        }
    }

    override fun pushCFunction(reference: LuaReference) {
        referencePush(reference)

        if (!isCFunction()) {
            pop()
            throw LuaException("Reference is not a C function")
        }
    }

    override fun referenceCreate(): LuaReference {
        canAllocate(scope.references.size)
        canConsume(1)

        val id = access.referenceCreate(lua())
        check(id >= 0) { "Cannot create reference" }

        val reference = LuaReference()
        scope.references[reference] = id
        return reference
    }

    private fun referenceId(reference: LuaReference): Int {
        lua()
        return checkNotNull(scope.references[reference]) { "Reference expired or owned by another module" }
    }

    override fun referencePush(reference: LuaReference) {
        room()
        access.referencePush(lua(), referenceId(reference))
    }

    override fun referenceFree(reference: LuaReference) {
        access.referenceFree(lua(), referenceId(reference))
        scope.references.remove(reference)
    }

    override fun pushUserType(value: Any, type: Int) {
        canAllocate(scope.userValues.size)
        require(type in scope.types) { "Userdata type is not owned by this module" }
        room()

        val token = access.pushUserType(lua(), type)
        check(token > 0) { "Could not create userdata" }
        scope.userValues[token] = value
    }

    override fun getUserType(index: Int, type: Int): Any? {
        lua()
        if (type !in scope.types) return null

        val token = access.getUserType(lua(), index, type)
        return scope.userValues[token]
    }

    override fun setUserType(index: Int, type: Int, value: Any?) {
        require(type in scope.types) { "Userdata type is not owned by this module" }

        val token = access.getUserType(lua(), index, type)
        check(token in scope.userValues) { "Invalid or expired userdata" }

        if (value == null) {
            access.invalidateUserType(lua(), index, type, token)
            scope.userValues.remove(token)
        } else {
            scope.userValues[token] = value
        }
    }

    override fun throwError(message: String): Nothing {
        lua()
        throw LuaException(message)
    }

    override fun argError(argument: Int, message: String): Nothing {
        lua()
        throw LuaArgumentException(argument, null, message)
    }

    override fun argError(argument: Int, name: String, message: String): Nothing {
        lua()
        throw LuaArgumentException(argument, name, message)
    }

    override fun setCallbackActor(actor: String?) {
        lua()
        check(callbackId != 0) { "Callback actor is only available during a Lua callback" }
        callbackActor = actor
    }
}
