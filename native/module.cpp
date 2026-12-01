#include "bridge.hpp"

GMOD_DLL_EXPORT int gmod13_open(lua_State *state) {
    auto *LUA = state->luabase;

    startupTrace("gmod13_open");

    if (poisoned.load()) {
        LUA->ThrowError("Kotlin core is in an invalid lifecycle state; restart server");
        return 0;
    }

    const auto current = std::this_thread::get_id();
    std::thread::id unclaimed;
    if (!ownerThread.compare_exchange_strong(unclaimed, current) && unclaimed != current) {
        LUA->ThrowError("Kotlin core opened on a different thread; restart server");
        return 0;
    }

    if (activeLua == LUA) return 0;
    if (activeLua || !initializeJvm()) {
        LUA->ThrowError("Kotlin core could not start (see server console)");
        return 0;
    }

    bool failed;
    {
        StateFrame stateFrame(state);

        startupTrace("inspect Lua stack");
        const int top = LUA->Top();
        activeLua = LUA;

        {
            JavaFrame frame;
            startupTrace("Runtime.open (register core Lua globals)");
            const jint status = mainEnv->CallStaticIntMethod(runtime, openMethod, address(LUA));
            failed = javaException(mainEnv) || status != 0;
        }

        failed = !ensureNumericLocale() || failed;
        LUA->SetState(state);
        trim(LUA, top);

        if (failed) {
            clearResources(LUA);
            activeLua = nullptr;
        }
    }

    if (failed) {
        LUA->ThrowError("Kotlin core open failed (see server console)");
        return 0;
    }

    startupTrace("Lua session open complete");
    return 0;
}

GMOD_DLL_EXPORT int gmod13_close(lua_State *state) {
    auto *LUA = state->luabase;

    if (!isOwnerThread()) {
        poisoned.store(true);
        fail("Kotlin core close on wrong thread; restart the server");
        return 0;
    }

    if (activeLua != LUA) return 0;
    if (javaDepth) {
        poisoned.store(true);
        fail("Cannot close Lua while Java callbacks are active; restart server");
        return 0;
    }

    StateFrame stateFrame(state);
    const int top = LUA->Top();
    {
        JavaFrame frame;
        const jint status = mainEnv->CallStaticIntMethod(runtime, closeMethod, address(LUA));
        if (javaException(mainEnv) || status != 0) {
            poisoned.store(true);
            fail("Kotlin core could not close its Lua session; restart server");
        }
    }

    LUA->SetState(state);
    if (!ensureNumericLocale()) poisoned.store(true);

    clearResources(LUA);
    trim(LUA, top);
    activeLua = nullptr;

    return 0;
}
