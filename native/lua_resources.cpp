#include "bridge.hpp"

#include <climits>
#include <cmath>

static int nextUserToken = 1;

namespace {
    LUA_FUNCTION (createType) {
        const int type = LUA->CreateMetaTable(LUA->GetString(1));
        LUA->PushNumber(type);
        return 2;
    }

    LUA_FUNCTION (pushUserdata) {
        const auto token = static_cast<uintptr_t>(LUA->GetNumber(1));
        const auto type = static_cast<int>(LUA->GetNumber(2));
        LUA->PushUserType(reinterpret_cast<void *>(token), type);
        return 1;
    }
}

static jint JNICALL nCreateMetaTable(JNIEnv *env, jobject, jlong ptr, jbyteArray name) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return -1;

    std::string text;
    if (!bytes(env, name, text) || text.empty() || text.find('\0') != std::string::npos) return -1;

    lua->PushCFunction(createType);
    lua->PushString(text.c_str(), static_cast<unsigned int>(text.size()));
    if (!protectedCall(env, lua, 1, 2)) return -1;

    const int type = static_cast<int>(lua->GetNumber(-1));
    lua->Pop();
    if (type < Type::Type_Count || type > UCHAR_MAX) {
        lua->Pop();
        stateError(env, "No custom metatable type available");
        return -1;
    }

    customTypes.insert(type);
    return type;
}

static jboolean JNICALL nPushMetaTable(JNIEnv *env, jobject, jlong ptr, jint type) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || type < 0 || (type >= Type::Type_Count && !customTypes.count(type))) return JNI_FALSE;

    return lua->PushMetaTable(type);
}

static jint JNICALL nReferenceCreate(JNIEnv *env, jobject, jlong ptr) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || lua->Top() == 0 || lua->IsType(-1, Type::Nil)) {
        argumentError(env, "Cannot reference nil or an empty stack");
        return -1;
    }

    const int ref = lua->ReferenceCreate();
    if (ref >= 0) valueRefs.insert(ref);
    return ref;
}

static void JNICALL nReferencePush(JNIEnv *env, jobject, jlong ptr, jint reference) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;

    if (!valueRefs.count(reference)) {
        stateError(env, "Reference expired");
        return;
    }

    lua->ReferencePush(reference);
}

static void JNICALL nReferenceFree(JNIEnv *env, jobject, jlong ptr, jint reference) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;

    if (valueRefs.erase(reference)) lua->ReferenceFree(reference);
}

static jint JNICALL nPushUserType(JNIEnv *env, jobject, jlong ptr, jint type) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || !customTypes.count(type) || nextUserToken == INT_MAX) return 0;

    if (userdataTableRef < 0) {
        lua->CreateTable();
        userdataTableRef = lua->ReferenceCreate();
        if (userdataTableRef < 0) return 0;
    }

    const int token = nextUserToken++;
    lua->PushCFunction(pushUserdata);
    lua->PushNumber(token);
    lua->PushNumber(type);
    if (!protectedCall(env, lua, 2, 1)) return 0;

    lua->Push(-1);
    const int reference = lua->ReferenceCreate();
    if (reference < 0) {
        lua->Pop();
        return 0;
    }

    userTokens.emplace(token, UserToken{type, reference});

    lua->ReferencePush(userdataTableRef);
    lua->Push(-2);
    lua->PushNumber(token);
    lua->RawSet(-3);
    lua->Pop();

    return token;
}

static int userToken(ILuaBase *lua, int index, int type) {
    if (userdataTableRef < 0 || !customTypes.count(type) || !valid(lua, index) ||
        !lua->IsType(index, type))
        return 0;

    index = absolute(lua, index);
    lua->ReferencePush(userdataTableRef);
    lua->Push(index);
    lua->RawGet(-2);
    const double value = lua->IsType(-1, Type::Number) ? lua->GetNumber(-1) : 0;
    lua->Pop(2);

    if (!(value >= 1 && value < INT_MAX && std::floor(value) == value)) return 0;

    const int token = static_cast<int>(value);
    const auto it = userTokens.find(token);
    if (it == userTokens.end() || it->second.type != type) return 0;

    lua->ReferencePush(it->second.reference);
    const bool matches = lua->RawEqual(index, -1) != 0;
    lua->Pop();
    return matches ? token : 0;
}

static void releaseUserToken(ILuaBase *lua, int token) {
    const auto it = userTokens.find(token);
    if (it == userTokens.end()) return;

    lua->ReferencePush(userdataTableRef);
    lua->ReferencePush(it->second.reference);
    lua->SetUserType(-1, nullptr);
    lua->PushNil();
    lua->RawSet(-3);
    lua->Pop();

    lua->ReferenceFree(it->second.reference);
    userTokens.erase(it);

    if (userTokens.empty()) {
        lua->ReferenceFree(userdataTableRef);
        userdataTableRef = -1;
    }
}

static jint JNICALL nGetUserType(JNIEnv *env, jobject, jlong ptr, jint index, jint type) {
    auto *lua = checkedLua(env, ptr);
    return lua ? userToken(lua, index, type) : 0;
}

static void JNICALL nInvalidateUserType(JNIEnv *env, jobject, jlong ptr, jint index, jint type, jint token) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;

    if (token <= 0 || userToken(lua, index, type) != token) {
        argumentError(env, "Invalid managed userdata");
        return;
    }

    releaseUserToken(lua, token);
}

static void JNICALL nReleaseUserType(JNIEnv *env, jobject, jlong ptr, jint token) {
    if (auto *lua = checkedLua(env, ptr)) releaseUserToken(lua, token);
}

bool registerResources(JNIEnv *env, jclass cls) {
    JNINativeMethod methods[] = {
        NATIVE("createMetaTable", "(J[B)I", nCreateMetaTable),
        NATIVE("pushMetaTable", "(JI)Z", nPushMetaTable),
        NATIVE("referenceCreate", "(J)I", nReferenceCreate),
        NATIVE("referencePush", "(JI)V", nReferencePush),
        NATIVE("referenceFree", "(JI)V", nReferenceFree),
        NATIVE("pushUserType", "(JI)I", nPushUserType),
        NATIVE("getUserType", "(JII)I", nGetUserType),
        NATIVE("invalidateUserType", "(JIII)V", nInvalidateUserType),
        NATIVE("releaseUserType", "(JI)V", nReleaseUserType),
    };
    return env->RegisterNatives(cls, methods, std::size(methods)) == JNI_OK;
}
