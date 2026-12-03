package gmod

/** Tables available directly from the Lua state through [ILua.pushSpecial]. */
enum class Special(internal val value: Int) {
    /** The realm's global table. */
    GLOB(0),

    /** The current Lua environment. */
    ENV(1),

    /** The Lua registry for the current state. */
    REG(2)
}

/** IDs from the Facepunch ILuaBase SDK. Custom types use integer IDs. */
enum class LuaType(val id: Int) {
    NONE(-1),
    NIL(0),
    BOOL(1),
    LIGHT_USERDATA(2),
    NUMBER(3),
    STRING(4),
    TABLE(5),
    FUNCTION(6),
    USERDATA(7),
    THREAD(8),
    ENTITY(9),
    VECTOR(10),
    ANGLE(11),
    PHYS_OBJ(12),
    SAVE(13),
    RESTORE(14),
    DAMAGE_INFO(15),
    EFFECT_DATA(16),
    MOVE_DATA(17),
    RECIPIENT_FILTER(18),
    USER_CMD(19),
    SCRIPTED_VEHICLE(20),
    MATERIAL(21),
    PANEL(22),
    PARTICLE(23),
    PARTICLE_EMITTER(24),
    TEXTURE(25),
    USER_MSG(26),
    CON_VAR(27),
    IMESH(28),
    MATRIX(29),
    SOUND(30),
    PIXEL_VIS_HANDLE(31),
    DLIGHT(32),
    VIDEO(33),
    FILE(34),
    LOCOMOTION(35),
    PATH(36),
    NAV_AREA(37),
    SOUND_HANDLE(38),
    NAV_LADDER(39),
    PARTICLE_SYSTEM(40),
    PROJECTED_TEXTURE(41),
    PHYS_COLLIDE(42),
    SURFACE_INFO(43)
}

/** A snapshot of a Lua vector. Updating the Lua value requires writing it back through [ILua]. */
data class LuaVector(val x: Float, val y: Float, val z: Float)

/** A detached snapshot of the angle returned by [ILua.getAngle]. */
data class LuaAngle(val pitch: Float, val yaw: Float, val roll: Float)

/** A reference is owned by one module in one Lua session. */
class LuaReference internal constructor()

/** Handle for a managed C closure. Releasing it disables all its Lua copies. */
class LuaFunction internal constructor(internal val id: Int)

/** Raised by [ILua.call] on a Lua error, and by Kotlin code to report a Lua-facing error. */
open class LuaException(message: String) : RuntimeException(message)
