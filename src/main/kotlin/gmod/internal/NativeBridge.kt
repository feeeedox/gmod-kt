package gmod.internal

/**
 * The interface for the native Lua access.
 */
internal interface LuaAccess {
    fun unsupported(): Nothing = throw UnsupportedOperationException("Not implemented by LuaAccess")

    fun top(lua: Long): Int
    fun push(lua: Long, index: Int): Unit = unsupported()
    fun insert(lua: Long, index: Int): Unit = unsupported()
    fun remove(lua: Long, index: Int): Unit = unsupported()
    fun pop(lua: Long, count: Int): Boolean
    fun pushSpecial(lua: Long, value: Int)

    fun getType(lua: Long, index: Int): Int = unsupported()
    fun getTypeName(lua: Long, type: Int): String? = unsupported()
    fun pushNil(lua: Long)
    fun pushBool(lua: Long, value: Boolean): Unit = unsupported()
    fun getBool(lua: Long, index: Int): Boolean = unsupported()
    fun pushNumber(lua: Long, value: Double)
    fun getNumber(lua: Long, index: Int): Double
    fun pushString(lua: Long, value: ByteArray)
    fun getString(lua: Long, index: Int): ByteArray?
    fun pushVector(lua: Long, x: Float, y: Float, z: Float): Unit = unsupported()
    fun getVector(lua: Long, index: Int): FloatArray = unsupported()
    fun pushAngle(lua: Long, pitch: Float, yaw: Float, roll: Float): Unit = unsupported()
    fun getAngle(lua: Long, index: Int): FloatArray = unsupported()
    fun objLen(lua: Long, index: Int): Int = unsupported()

    fun createTable(lua: Long): Unit = unsupported()
    fun getTable(lua: Long, index: Int): Unit = unsupported()
    fun setTable(lua: Long, index: Int): Unit = unsupported()
    fun getField(lua: Long, index: Int, name: ByteArray): Boolean
    fun setField(lua: Long, index: Int, name: ByteArray): Unit = unsupported()
    fun rawGet(lua: Long, index: Int): Unit = unsupported()
    fun rawSet(lua: Long, index: Int): Unit = unsupported()
    fun next(lua: Long, index: Int): Boolean = unsupported()
    fun equal(lua: Long, a: Int, b: Int): Boolean = unsupported()
    fun rawEqual(lua: Long, a: Int, b: Int): Boolean = unsupported()
    fun getMetaTable(lua: Long, index: Int): Boolean = unsupported()
    fun setMetaTable(lua: Long, index: Int): Unit = unsupported()

    fun createMetaTable(lua: Long, name: ByteArray): Int = unsupported()
    fun pushMetaTable(lua: Long, type: Int): Boolean = unsupported()
    fun referenceCreate(lua: Long): Int = unsupported()
    fun referencePush(lua: Long, reference: Int): Unit = unsupported()
    fun referenceFree(lua: Long, reference: Int): Unit = unsupported()
    fun pushUserType(lua: Long, type: Int): Int = unsupported()
    fun getUserType(lua: Long, index: Int, type: Int): Int = unsupported()
    fun invalidateUserType(lua: Long, index: Int, type: Int, token: Int): Unit = unsupported()
    fun releaseUserType(lua: Long, token: Int): Unit = unsupported()

    fun call(lua: Long, args: Int, results: Int): Int
    fun pCall(lua: Long, args: Int, results: Int, errorFunction: Int): Int = unsupported()
    fun register(lua: Long, name: ByteArray): Int
    fun unregister(lua: Long, name: ByteArray, id: Int)
    fun pushClosure(lua: Long, upvalues: Int): Int = unsupported()
    fun pushUpvalue(lua: Long, callbackId: Int, index: Int): Unit = unsupported()
    fun releaseFunction(lua: Long, id: Int): Unit = unsupported()
    fun isCFunction(lua: Long, index: Int): Boolean = unsupported()
}

internal object NativeBridge : LuaAccess {
    external override fun top(lua: Long): Int
    external override fun push(lua: Long, index: Int)
    external override fun insert(lua: Long, index: Int)
    external override fun remove(lua: Long, index: Int)
    external override fun pop(lua: Long, count: Int): Boolean
    external override fun pushSpecial(lua: Long, value: Int)

    external override fun getType(lua: Long, index: Int): Int
    external override fun getTypeName(lua: Long, type: Int): String?
    external override fun pushNil(lua: Long)
    external override fun pushBool(lua: Long, value: Boolean)
    external override fun getBool(lua: Long, index: Int): Boolean
    external override fun pushNumber(lua: Long, value: Double)
    external override fun getNumber(lua: Long, index: Int): Double
    external override fun pushString(lua: Long, value: ByteArray)
    external override fun getString(lua: Long, index: Int): ByteArray?
    external override fun pushVector(lua: Long, x: Float, y: Float, z: Float)
    external override fun getVector(lua: Long, index: Int): FloatArray
    external override fun pushAngle(lua: Long, pitch: Float, yaw: Float, roll: Float)
    external override fun getAngle(lua: Long, index: Int): FloatArray
    external override fun objLen(lua: Long, index: Int): Int

    external override fun createTable(lua: Long)
    external override fun getTable(lua: Long, index: Int)
    external override fun setTable(lua: Long, index: Int)
    external override fun getField(lua: Long, index: Int, name: ByteArray): Boolean
    external override fun setField(lua: Long, index: Int, name: ByteArray)
    external override fun rawGet(lua: Long, index: Int)
    external override fun rawSet(lua: Long, index: Int)
    external override fun next(lua: Long, index: Int): Boolean
    external override fun equal(lua: Long, a: Int, b: Int): Boolean
    external override fun rawEqual(lua: Long, a: Int, b: Int): Boolean
    external override fun getMetaTable(lua: Long, index: Int): Boolean
    external override fun setMetaTable(lua: Long, index: Int)

    external override fun createMetaTable(lua: Long, name: ByteArray): Int
    external override fun pushMetaTable(lua: Long, type: Int): Boolean
    external override fun referenceCreate(lua: Long): Int
    external override fun referencePush(lua: Long, reference: Int)
    external override fun referenceFree(lua: Long, reference: Int)
    external override fun pushUserType(lua: Long, type: Int): Int
    external override fun getUserType(lua: Long, index: Int, type: Int): Int
    external override fun invalidateUserType(lua: Long, index: Int, type: Int, token: Int)
    external override fun releaseUserType(lua: Long, token: Int)

    external override fun call(lua: Long, args: Int, results: Int): Int
    external override fun pCall(lua: Long, args: Int, results: Int, errorFunction: Int): Int
    external override fun register(lua: Long, name: ByteArray): Int
    external override fun unregister(lua: Long, name: ByteArray, id: Int)
    external override fun pushClosure(lua: Long, upvalues: Int): Int
    external override fun pushUpvalue(lua: Long, callbackId: Int, index: Int)
    external override fun releaseFunction(lua: Long, id: Int)
    external override fun isCFunction(lua: Long, index: Int): Boolean
}
