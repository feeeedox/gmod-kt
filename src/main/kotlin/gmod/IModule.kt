package gmod

/** Entry point named by `Gmod-Module-Class` in the JAR manifest. It needs a public no-arg constructor. */
interface IModule {
    /** Display name used in messages. The JAR file name determines the module ID. */
    val name: String
    val moduleVersion: String

    /**
     * Initializes a fresh instance for this Lua session. Leave the stack at its entry height.
     * The server bridge passes true for [isServerside] and false for [isMultithreaded].
     */
    fun load(lua: ILua, isServerside: Boolean, isMultithreaded: Boolean)

    /**
     * Releases resources such as jobs and connections, including after a partial load failure.
     * Leave the stack at its entry height. The runtime has already disabled this module's callbacks.
     */
    fun unload(lua: ILua) {}
}
