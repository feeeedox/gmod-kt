#include "bridge.hpp"

static jint JNICALL nTop(JNIEnv *env, jobject, jlong ptr) {
    auto *lua = checkedLua(env, ptr);
    return lua ? lua->Top() : 0;
}

static void JNICALL nPush(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (checkedIndex(env, lua, index)) lua->Push(index);
}

static void JNICALL nInsert(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (checkedIndex(env, lua, index)) lua->Insert(index);
}

static void JNICALL nRemove(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (checkedIndex(env, lua, index)) lua->Remove(index);
}

static jboolean JNICALL nPop(JNIEnv *env, jobject, jlong ptr, jint count) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || count < 0 || count > lua->Top()) return JNI_FALSE;

    if (count) lua->Pop(count);
    return JNI_TRUE;
}

static void JNICALL nPushSpecial(JNIEnv *env, jobject, jlong ptr, jint value) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;
    if (value < SPECIAL_GLOB || value > SPECIAL_REG) {
        argumentError(env, "Invalid Lua special");
        return;
    }

    lua->PushSpecial(value);
}

bool registerStack(JNIEnv *env, jclass cls) {
    JNINativeMethod methods[] = {
        NATIVE("top", "(J)I", nTop),
        NATIVE("push", "(JI)V", nPush),
        NATIVE("insert", "(JI)V", nInsert),
        NATIVE("remove", "(JI)V", nRemove),
        NATIVE("pop", "(JI)Z", nPop),
        NATIVE("pushSpecial", "(JI)V", nPushSpecial),
    };
    return env->RegisterNatives(cls, methods, sizeof(methods) / sizeof(methods[0])) == JNI_OK;
}
