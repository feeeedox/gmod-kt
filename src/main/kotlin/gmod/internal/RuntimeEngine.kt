package gmod.internal

import gmod.*
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.*
import java.util.jar.JarFile

private const val CORE_GLOBAL = "kotlin"

private data class LoadedModule(
    val module: IModule,
    val loader: URLClassLoader,
    val scope: Scope
)

/**
 * Provides the runtime engine for the native Lua access. It manages the lifecycle of loaded modules, callbacks, and Lua state.
 * It ensures that modules are loaded and unloaded correctly, and that callbacks are executed in a safe manner.
 */
internal class RuntimeEngine(
    private val access: LuaAccess,
    private val home: () -> Path
) {
    private val jvmId = UUID.randomUUID().toString()
    private var generation = 0L

    private val desired = linkedSetOf<String>()
    private var configured = false

    private val modules = linkedMapOf<String, LoadedModule>()
    private val callbacks = mutableMapOf<Int, Callback>()
    private var core = Scope(RuntimeEngine::class.java.classLoader)
    private var coreApi: LuaReference? = null

    private var realm = 0L
    private var owner: Thread? = null
    private var active = false
    private var callbackDepth = 0
    private var readingCallSite = false
    private var managing = false

    private inline fun <T> withLoader(loader: ClassLoader, action: () -> T): T {
        val thread = Thread.currentThread()
        val previous = thread.contextClassLoader
        thread.contextClassLoader = loader
        return try {
            action()
        } finally {
            thread.contextClassLoader = previous
        }
    }

    private fun report(e: Throwable) {
        System.err.println("[gmod-kt] ${e.message ?: e.javaClass.simpleName}")
        e.printStackTrace()
    }

    private fun clean(address: Long, scope: Scope) {
        scope.callable = false
        val registrations = scope.registrations.toList()
        scope.registrations.clear()

        for ((id, _) in registrations) callbacks.remove(id)

        for ((id, name) in registrations) {
            try {
                if (name == null) access.releaseFunction(address, id)
                else access.unregister(address, name.encodeToByteArray(), id)
            } catch (e: Throwable) {
                report(e)
            }
        }

        for (reference in scope.references.values) {
            try {
                access.referenceFree(address, reference)
            } catch (e: Throwable) {
                report(e)
            }
        }

        for (token in scope.userValues.keys) {
            try {
                access.releaseUserType(address, token)
            } catch (e: Throwable) {
                report(e)
            }
        }

        scope.references.clear()
        scope.userValues.clear()
        scope.types.clear()
    }

    private fun readAutoload() {
        if (configured) return
        configured = true

        try {
            val config = home().resolve("autoload.txt")
            if (!Files.isRegularFile(config)) return

            for (line in Files.readAllLines(config)) {
                val id = line.substringBefore('#').trim()
                if (id.isEmpty()) continue
                if (id.matches(Regex("[A-Za-z0-9_-]+"))) desired.add(id)
                else System.err.println("[gmod-kt] Ignoring invalid autoload ID: $id")
            }
        } catch (e: Exception) {
            report(e)
        }
    }

    fun open(address: Long): Int {
        if (address == 0L || active || realm != 0L || callbackDepth != 0) return -1

        realm = address
        owner = Thread.currentThread()
        core = Scope(RuntimeEngine::class.java.classLoader)
        readAutoload()
        val lua = NativeLua(access, address, core, callbacks, true)

        return try {
            lua.publishCoreApi(address)

            generation++
            core.callable = true
            active = true
            println("[gmod-kt] Lua session $generation ready (JVM $jvmId)")
            0
        } catch (e: Throwable) {
            report(e)
            active = false
            cleanCore(address)
            callbacks.clear()
            realm = 0
            owner = null
            -1
        } finally {
            lua.invalidate()
        }
    }

    private fun ILua.publishCoreApi(address: Long) {
        val initialTop = top
        try {
            pushSpecial(Special.GLOB)
            val globals = top
            pushString(CORE_GLOBAL)
            rawGet(globals)
            check(isType(-1, LuaType.NIL)) { "Lua global '$CORE_GLOBAL' already exists" }
            pop()

            createTable()
            val api = top

            fun bind(name: String, callback: LuaCallback) {
                pushCFunction("$CORE_GLOBAL.$name", callback)
                setField(api, name)
            }

            bind("load") {
                manage {
                    val id = getString(1)
                    pushString(loadModule(address, id))
                    desired.add(id)
                    1
                }
            }

            bind("list") {
                manage {
                    createTable()
                    val list = top
                    desired.forEachIndexed { index, id ->
                        pushNumber((index + 1).toDouble())
                        pushString(id)
                        rawSet(list)
                    }
                    1
                }
            }

            bind("loaded") {
                manage {
                    val id = getString(1)
                    pushBool(id in modules)
                    1
                }
            }

            bind("unload") {
                manage {
                    val id = getString(1)
                    validateId(id)
                    check(id in modules || id in desired) { "Module '$id' is not loaded" }
                    desired.remove(id)
                    if (id in modules) unloadModule(address, id)
                    pushString("unloaded: $id")
                    1
                }
            }

            bind("restore") {
                manage {
                    var restored = 0
                    var failed = 0

                    for (id in desired.toList()) {
                        if (id in modules) continue
                        try {
                            loadModule(address, id)
                            restored++
                        } catch (e: Throwable) {
                            report(e)
                            failed++
                        }
                    }

                    pushNumber(restored.toDouble())
                    pushNumber(failed.toDouble())
                    2
                }
            }

            bind("status") {
                pushString(jvmId)
                pushNumber(generation.toDouble())
                pushNumber(modules.size.toDouble())
                pushNumber(desired.size.toDouble())
                pushNumber(callbacks.size.toDouble())
                5
            }

            push(api)
            coreApi = referenceCreate()
            pushString(CORE_GLOBAL)
            push(api)
            rawSet(globals)
        } finally {
            setTop(initialTop)
        }
    }

    private fun cleanCore(address: Long) {
        val api = coreApi
        coreApi = null
        if (api != null) {
            try {
                val initialTop = access.top(address)
                val lua = NativeLua(access, address, core, callbacks, false, initialTop)
                try {
                    lua.pushSpecial(Special.GLOB)
                    val globals = lua.top
                    lua.pushString(CORE_GLOBAL)
                    lua.rawGet(globals)
                    lua.referencePush(api)

                    if (lua.rawEqual(-1, -2)) {
                        lua.pushString(CORE_GLOBAL)
                        lua.pushNil()
                        lua.rawSet(globals)
                    }
                } finally {
                    lua.invalidate()
                    trim(address, initialTop)
                }
            } catch (e: Throwable) {
                report(e)
            }
        }

        clean(address, core)
    }

    private fun ILua.manage(action: () -> Int): Int {
        if (managing || callbackDepth != 1) {
            pushNil()
            pushString("Module management cannot run from another callback")
            return 2
        }

        val initialTop = top
        managing = true

        return try {
            action()
        } catch (e: Throwable) {
            report(e)
            if (top > initialTop) pop(top - initialTop)
            pushNil()
            pushString(e.message ?: e.javaClass.simpleName)
            2
        } finally {
            managing = false
        }
    }

    private fun validateId(id: String) {
        require(id.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid module ID" }
    }

    private fun loadModule(address: Long, id: String): String {
        validateId(id)
        check(id !in modules) { "Module '$id' already loaded" }

        val root = home().resolve("modules")
        val jar = root.resolve("$id.jar")
        require(Files.isRegularFile(jar)) { "Module not found: $jar" }

        val className = JarFile(jar.toFile()).use {
            requireNotNull(it.manifest?.mainAttributes?.getValue("Gmod-Module-Class")) {
                "Missing Gmod-Module-Class manifest attribute"
            }
        }

        val urls = mutableListOf(jar.toUri().toURL())
        val libDir = root.resolve(id).resolve("lib")
        if (Files.isDirectory(libDir)) {
            Files.list(libDir).use { files ->
                files.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".jar") }
                    .sorted().forEach { urls.add(it.toUri().toURL()) }
            }
        }

        val loader = URLClassLoader(urls.toTypedArray(), IModule::class.java.classLoader)
        val scope = Scope(loader, id)
        val initialTop = access.top(address)
        val lua = NativeLua(access, address, scope, callbacks, true, initialTop)
        var instance: IModule? = null

        try {
            return withLoader(loader) {
                val module = loader.loadClass(className).asSubclass(IModule::class.java)
                    .getDeclaredConstructor().newInstance()
                instance = module
                module.load(lua, isServerside = true, isMultithreaded = false)
                check(lua.top == initialTop) { "Module load() left an unbalanced Lua stack" }
                val name = module.name
                scope.callable = true
                modules[id] = LoadedModule(module, loader, scope)
                println("[gmod-kt] Loaded $id ($name)")
                name
            }
        } catch (e: Throwable) {
            trim(address, initialTop)
            lua.invalidate()
            val cleanup = NativeLua(access, address, scope, callbacks, false, initialTop)

            try {
                withLoader(loader) { instance?.unload(cleanup) }
            } catch (cleanupError: Throwable) {
                e.addSuppressed(cleanupError)
            } finally {
                cleanup.invalidate()
                trim(address, initialTop)
                clean(address, scope)
                try {
                    loader.close()
                } catch (closeError: Throwable) {
                    e.addSuppressed(closeError)
                }
            }
            throw e
        } finally {
            trim(address, initialTop)
            lua.invalidate()
        }
    }

    private fun trim(address: Long, initialTop: Int) {
        val top = access.top(address)
        if (top > initialTop) check(access.pop(address, top - initialTop))
    }

    private fun unloadModule(address: Long, id: String) {
        validateId(id)
        val entry = modules.remove(id) ?: error("Module '$id' is not loaded")

        entry.scope.callable = false
        for (callbackId in entry.scope.registrations.keys) callbacks.remove(callbackId)

        val initialTop = access.top(address)
        val lua = NativeLua(access, address, entry.scope, callbacks, false, initialTop)

        try {
            withLoader(entry.loader) { entry.module.unload(lua) }
            check(lua.top == initialTop) { "Module unload() left an unbalanced Lua stack" }
        } finally {
            lua.invalidate()
            try {
                trim(address, initialTop)
                clean(address, entry.scope)
            } finally {
                entry.loader.close()
            }
        }

        println("[gmod-kt] Unloaded $id")
    }

    fun callback(address: Long, id: Int): Int {
        if (Thread.currentThread() !== owner || !active || realm != address || callbackDepth >= 32) return -1
        val entry = callbacks[id] ?: return -1
        if (!entry.scope.callable) return -1

        val lua = NativeLua(access, address, entry.scope, callbacks, false, callbackId = id)
        val initialTop = lua.top
        callbackDepth++

        return try {
            val count = withLoader(entry.scope.loader) { entry.function(lua) }
            require(count in 0..minOf(128, lua.top)) { "Invalid callback result count" }
            count
        } catch (e: Throwable) {
            try {
                trim(address, initialTop)
                val message = reportCallbackFailure(lua, entry, e)
                access.pushNil(address)
                access.pushString(address, message.encodeToByteArray())
                2
            } catch (_: Throwable) {
                -1
            }
        } finally {
            lua.invalidate()
            callbackDepth--
        }
    }

    private fun reportCallbackFailure(lua: NativeLua, entry: Callback, error: Throwable): String {
        val site = if (readingCallSite) null else {
            readingCallSite = true
            try {
                runCatching { lua.findLuaCallSite() }.getOrNull()
            } finally {
                readingCallSite = false
            }
        }
        val name = entry.name ?: site?.name ?: "Lua callback"
        val detail = error.message ?: error.javaClass.simpleName
        val message = "${name.asDiagnosticLine()}: $detail"
        val context = buildString {
            site?.location?.let { append(" | Lua: ${it.asDiagnosticLine()}") }
            lua.callbackActor?.takeIf { it.isNotBlank() }?.let {
                append(" | caller: ${it.take(128).asDiagnosticLine()}")
            }
        }

        System.err.println("[gmod-kt] [${entry.scope.id}] ${message.asDiagnosticLine()}$context")
        if (error !is LuaArgumentException) error.printStackTrace()
        return message
    }

    fun close(address: Long): Int {
        if (!active) return 0
        if (Thread.currentThread() !== owner || realm != address || callbackDepth != 0) return -1
        active = false

        try {
            for (id in modules.keys.toList().asReversed()) {
                try {
                    unloadModule(address, id)
                } catch (e: Throwable) {
                    report(e)
                }
            }

            cleanCore(address)
        } finally {
            modules.clear()
            callbacks.clear()
            realm = 0
            owner = null
            managing = false
        }

        println("[gmod-kt] Lua session $generation closed. Retained ${callbacks.size} callbacks and ${core.references.size} references")
        return 0
    }
}
