#include "bridge.hpp"

#include <climits>
#include <cmath>

static jint JNICALL nPCall(JNIEnv *env, jobject, jlong ptr, jint args, jint results, jint errorFunction) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || args < 0 || args >= lua->Top() || results < -1 || results > 128) return -1;

    if (errorFunction != 0) {
        if (!checkedType(env, lua, errorFunction, Type::Function)) return -1;
        errorFunction = absolute(lua, errorFunction);
        if (errorFunction >= lua->Top() - args) {
            argumentError(env, "Error handler must precede the function");
            return -1;
        }
    }

    const int status = lua->PCall(args, results, errorFunction);
    if (currentState) lua->SetState(currentState);
    return status;
}

static jint JNICALL nCall(JNIEnv *env, jobject obj, jlong ptr, jint args, jint results) {
    return nPCall(env, obj, ptr, args, results, 0);
}

static int invokeKotlin(lua_State *state) {
    if (!isOwnerThread()) return 0;

    StateFrame stateFrame(state);
    auto *LUA = state->luabase;

    const int initialTop = LUA->Top();
    if (!poisoned.load(std::memory_order_relaxed) && activeLua == LUA && mainEnv &&
        javaDepth < maxJavaDepth && LUA->IsType(firstUpvalue, Type::Number)) {
        const double rawId = LUA->GetNumber(firstUpvalue);

        if (rawId >= 1 && rawId < INT_MAX && std::floor(rawId) == rawId) {
            const int id = static_cast<int>(rawId);
            if (references.find(id) != references.end()) {
                const int previous = currentCallbackId;
                currentCallbackId = id;
                JavaFrame frame;

                const jint result = mainEnv->CallStaticIntMethod(runtime, callbackMethod, address(LUA), id);
                const bool failed = javaException(mainEnv);
                currentCallbackId = previous;

                if (!failed && result >= 0 && result <= LUA->Top()) return result;
            }
        }
    }

    trim(LUA, initialTop);
    LUA->PushNil();
    LUA->PushString("Kotlin callback failed, depth limit exceeded or module is unloaded");
    return 2;
}

static jint JNICALL nRegister(JNIEnv *env, jobject, jlong ptr, jbyteArray name) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return -1;

    std::string key;
    if (!bytes(env, name, key) || nextId == INT_MAX) return -1;

    lua->PushSpecial(SPECIAL_GLOB);
    lua->PushString(key.c_str(), static_cast<unsigned int>(key.size()));
    lua->RawGet(-2);
    if (!lua->IsType(-1, Type::Nil)) {
        lua->Pop(2);
        return -1;
    }
    lua->Pop();

    const int id = nextId++;
    lua->PushString(key.c_str(), static_cast<unsigned int>(key.size()));
    lua->PushNumber(id);
    lua->PushCClosure(invokeKotlin, 1);
    lua->Push(-1);
    references.emplace(id, CallbackRef{lua->ReferenceCreate(), 0});

    lua->RawSet(-3);
    lua->Pop();
    return id;
}

static void JNICALL nUnregister(JNIEnv *env, jobject, jlong ptr, jbyteArray name, jint id) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;

    auto it = references.find(id);
    if (it == references.end() || it->second.reference < 0) return;

    std::string key;
    if (!bytes(env, name, key)) return;

    lua->PushSpecial(SPECIAL_GLOB);
    lua->PushString(key.c_str(), static_cast<unsigned int>(key.size()));
    lua->RawGet(-2);
    lua->ReferencePush(it->second.reference);
    const bool ours = lua->RawEqual(-1, -2) != 0;
    lua->Pop(2);

    if (ours) {
        lua->PushString(key.c_str(), static_cast<unsigned int>(key.size()));
        lua->PushNil();
        lua->RawSet(-3);
    }

    lua->Pop();
    lua->ReferenceFree(it->second.reference);
    references.erase(it);
}

static jint JNICALL nPushClosure(JNIEnv *env, jobject, jlong ptr, jint upvalues) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || upvalues < 0 || upvalues > 59 || upvalues > lua->Top() || nextId == INT_MAX) return -1;

    const int id = nextId++;
    lua->PushNumber(id);
    if (upvalues) lua->Insert(-upvalues - 1);
    lua->PushCClosure(invokeKotlin, upvalues + 1);
    references.emplace(id, CallbackRef{-1, upvalues});
    return id;
}

static void JNICALL nPushUpvalue(JNIEnv *env, jobject, jlong ptr, jint id, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;

    const auto it = references.find(id);
    if (id != currentCallbackId || it == references.end() || index < 1 || index > it->second.upvalues) {
        argumentError(env, "Invalid closure upvalue or callback context");
        return;
    }

    lua->Push(firstUpvalue - index);
}

static void JNICALL nReleaseFunction(JNIEnv *env, jobject, jlong ptr, jint id) {
    if (!checkedLua(env, ptr)) return;

    const auto it = references.find(id);
    if (it != references.end() && it->second.reference < 0) references.erase(it);
}

static jboolean JNICALL nIsCFunction(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedIndex(env, lua, index) && lua->IsType(index, Type::Function) &&
           lua->GetCFunction(index) != nullptr;
}

bool registerFunctions(JNIEnv *env, jclass cls) {
    JNINativeMethod methods[] = {
        NATIVE("call", "(JII)I", nCall),
        NATIVE("pCall", "(JIII)I", nPCall),
        NATIVE("register", "(J[B)I", nRegister),
        NATIVE("unregister", "(J[BI)V", nUnregister),
        NATIVE("pushClosure", "(JI)I", nPushClosure),
        NATIVE("pushUpvalue", "(JII)V", nPushUpvalue),
        NATIVE("releaseFunction", "(JI)V", nReleaseFunction),
        NATIVE("isCFunction", "(JI)Z", nIsCFunction),
    };
    return env->RegisterNatives(cls, methods, std::size(methods)) == JNI_OK;
}
