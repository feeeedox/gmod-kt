#include "bridge.hpp"

namespace {
    LUA_FUNCTION (getTable) {
        LUA->GetTable(1);
        return 1;
    }

    LUA_FUNCTION (setTable) {
        LUA->SetTable(1);
        return 0;
    }

    LUA_FUNCTION (rawGet) {
        LUA->RawGet(1);
        return 1;
    }

    LUA_FUNCTION (rawSet) {
        LUA->RawSet(1);
        return 0;
    }

    LUA_FUNCTION (nextPair) {
        if (LUA->Next(1)) {
            LUA->PushBool(true);
        } else {
            LUA->PushNil();
            LUA->PushNil();
            LUA->PushBool(false);
        }
        return 3;
    }

    LUA_FUNCTION (equalValues) {
        LUA->PushBool(LUA->Equal(1, 2) != 0);
        return 1;
    }

    LUA_FUNCTION (setMeta) {
        LUA->SetMetaTable(1);
        return 0;
    }

    bool operands(JNIEnv *env, ILuaBase *lua, int index, int count) {
        if (!checkedIndex(env, lua, index)) return false;
        if (lua->Top() < count || absolute(lua, index) > lua->Top() - count) {
            argumentError(env, "Missing table or operands");
            return false;
        }
        return true;
    }

    void tableGet(JNIEnv *env, ILuaBase *lua, int index, CFunc function) {
        if (!operands(env, lua, index, 1)) return;

        const int table = absolute(lua, index);
        const int key = lua->Top();
        lua->PushCFunction(function);
        lua->Push(table);
        lua->Push(key);

        if (protectedCall(env, lua, 2, 1)) lua->Remove(key);
    }

    void tableSet(JNIEnv *env, ILuaBase *lua, int index, CFunc function) {
        if (!operands(env, lua, index, 2)) return;

        const int table = absolute(lua, index);
        const int value = lua->Top();
        lua->PushCFunction(function);
        lua->Push(table);
        lua->Push(value - 1);
        lua->Push(value);

        if (protectedCall(env, lua, 3, 0)) lua->Pop(2);
    }
}

static void JNICALL nCreateTable(JNIEnv *env, jobject, jlong ptr) {
    if (auto *lua = checkedLua(env, ptr)) lua->CreateTable();
}

static void JNICALL nGetTable(JNIEnv *env, jobject, jlong ptr, jint index) {
    tableGet(env, checkedLua(env, ptr), index, getTable);
}

static void JNICALL nSetTable(JNIEnv *env, jobject, jlong ptr, jint index) {
    tableSet(env, checkedLua(env, ptr), index, setTable);
}

static void JNICALL nRawGet(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (checkedType(env, lua, index, Type::Table)) tableGet(env, lua, index, rawGet);
}

static void JNICALL nRawSet(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (checkedType(env, lua, index, Type::Table)) tableSet(env, lua, index, rawSet);
}

static jboolean JNICALL nGetField(JNIEnv *env, jobject, jlong ptr, jint index, jbyteArray name) {
    auto *lua = checkedLua(env, ptr);
    if (!checkedIndex(env, lua, index)) return JNI_FALSE;

    std::string key;
    if (!bytes(env, name, key)) return JNI_FALSE;

    const int table = absolute(lua, index);
    lua->PushCFunction(getTable);
    lua->Push(table);
    lua->PushString(key.c_str(), static_cast<unsigned int>(key.size()));
    return protectedCall(env, lua, 2, 1);
}

static void JNICALL nSetField(JNIEnv *env, jobject, jlong ptr, jint index, jbyteArray name) {
    auto *lua = checkedLua(env, ptr);
    if (!operands(env, lua, index, 1)) return;

    std::string key;
    if (!bytes(env, name, key)) return;

    const int table = absolute(lua, index);
    const int value = lua->Top();
    lua->PushCFunction(setTable);
    lua->Push(table);
    lua->PushString(key.c_str(), static_cast<unsigned int>(key.size()));
    lua->Push(value);

    if (protectedCall(env, lua, 3, 0)) lua->Pop();
}

static jboolean JNICALL nNext(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (!checkedType(env, lua, index, Type::Table) || !operands(env, lua, index, 1)) return JNI_FALSE;

    const int table = absolute(lua, index);
    const int key = lua->Top();
    lua->PushCFunction(nextPair);
    lua->Push(table);
    lua->Push(key);

    if (!protectedCall(env, lua, 2, 3)) return JNI_FALSE;

    const bool found = lua->GetBool(-1);
    lua->Pop();
    lua->Remove(key);
    if (!found) lua->Pop(2);
    return found;
}

static jboolean JNICALL nEqual(JNIEnv *env, jobject, jlong ptr, jint a, jint b) {
    auto *lua = checkedLua(env, ptr);
    if (!checkedIndex(env, lua, a) || !checkedIndex(env, lua, b)) return JNI_FALSE;

    a = absolute(lua, a);
    b = absolute(lua, b);
    lua->PushCFunction(equalValues);
    lua->Push(a);
    lua->Push(b);

    if (!protectedCall(env, lua, 2, 1)) return JNI_FALSE;

    const bool equal = lua->GetBool(-1);
    lua->Pop();
    return equal;
}

static jboolean JNICALL nRawEqual(JNIEnv *env, jobject, jlong ptr, jint a, jint b) {
    auto *lua = checkedLua(env, ptr);
    return checkedIndex(env, lua, a) && checkedIndex(env, lua, b) && lua->RawEqual(a, b);
}

static jboolean JNICALL nGetMetaTable(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedIndex(env, lua, index) && lua->GetMetaTable(index);
}

static void JNICALL nSetMetaTable(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (!operands(env, lua, index, 1)) return;

    if (!lua->IsType(-1, Type::Table) && !lua->IsType(-1, Type::Nil)) {
        argumentError(env, "Expected metatable or nil");
        return;
    }

    const int target = absolute(lua, index);
    const int meta = lua->Top();
    lua->PushCFunction(setMeta);
    lua->Push(target);
    lua->Push(meta);

    if (protectedCall(env, lua, 2, 0)) lua->Pop();
}

bool registerTables(JNIEnv *env, jclass cls) {
    JNINativeMethod methods[] = {
        NATIVE("createTable", "(J)V", nCreateTable),
        NATIVE("getTable", "(JI)V", nGetTable),
        NATIVE("setTable", "(JI)V", nSetTable),
        NATIVE("getField", "(JI[B)Z", nGetField),
        NATIVE("setField", "(JI[B)V", nSetField),
        NATIVE("rawGet", "(JI)V", nRawGet),
        NATIVE("rawSet", "(JI)V", nRawSet),
        NATIVE("next", "(JI)Z", nNext),
        NATIVE("equal", "(JII)Z", nEqual),
        NATIVE("rawEqual", "(JII)Z", nRawEqual),
        NATIVE("getMetaTable", "(JI)Z", nGetMetaTable),
        NATIVE("setMetaTable", "(JI)V", nSetMetaTable),
    };
    return env->RegisterNatives(cls, methods, sizeof(methods) / sizeof(methods[0])) == JNI_OK;
}
