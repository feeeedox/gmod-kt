#include "bridge.hpp"

#include <climits>

static jint JNICALL nGetType(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return lua && valid(lua, index) ? lua->GetType(index) : Type::None;
}

static jstring JNICALL nGetTypeName(JNIEnv *env, jobject, jlong ptr, jint type) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || type < Type::Nil || type >= Type::Type_Count) return nullptr;

    const char *name = lua->GetTypeName(type);
    return name ? env->NewStringUTF(name) : nullptr;
}

static void JNICALL nPushNil(JNIEnv *env, jobject, jlong ptr) {
    if (auto *lua = checkedLua(env, ptr)) lua->PushNil();
}

static void JNICALL nPushBool(JNIEnv *env, jobject, jlong ptr, jboolean value) {
    if (auto *lua = checkedLua(env, ptr)) lua->PushBool(value != JNI_FALSE);
}

static jboolean JNICALL nGetBool(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedType(env, lua, index, Type::Bool) && lua->GetBool(index);
}

static void JNICALL nPushNumber(JNIEnv *env, jobject, jlong ptr, jdouble value) {
    if (auto *lua = checkedLua(env, ptr)) lua->PushNumber(value);
}

static jdouble JNICALL nGetNumber(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedType(env, lua, index, Type::Number) ? lua->GetNumber(index) : 0;
}

static void JNICALL nPushString(JNIEnv *env, jobject, jlong ptr, jbyteArray value) {
    auto *lua = checkedLua(env, ptr);
    if (!lua) return;

    std::string text;
    if (bytes(env, value, text)) lua->PushString(text.c_str(), static_cast<unsigned int>(text.size()));
}

static jbyteArray JNICALL nGetString(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    if (!lua || !valid(lua, index) || !lua->IsType(index, Type::String)) return nullptr;

    unsigned int length = 0;
    const char *text = lua->GetString(index, &length);
    if (!text || length > INT_MAX) return nullptr;

    auto result = env->NewByteArray(static_cast<jsize>(length));
    if (result && length) {
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(length), reinterpret_cast<const jbyte *>(text));
    }
    return result;
}

static Vector makeVector(float x, float y, float z) {
    Vector value;
    value.x = x;
    value.y = y;
    value.z = z;
    return value;
}

static jfloatArray components(JNIEnv *env, const Vector &value) {
    const jfloat data[] = {value.x, value.y, value.z};
    auto result = env->NewFloatArray(3);
    if (result) env->SetFloatArrayRegion(result, 0, 3, data);
    return result;
}

static void JNICALL nPushVector(JNIEnv *env, jobject, jlong ptr, jfloat x, jfloat y, jfloat z) {
    if (auto *lua = checkedLua(env, ptr)) lua->PushVector(makeVector(x, y, z));
}

static jfloatArray JNICALL nGetVector(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedType(env, lua, index, Type::Vector) ? components(env, lua->GetVector(index)) : nullptr;
}

static void JNICALL nPushAngle(JNIEnv *env, jobject, jlong ptr, jfloat x, jfloat y, jfloat z) {
    if (auto *lua = checkedLua(env, ptr)) lua->PushAngle(makeVector(x, y, z));
}

static jfloatArray JNICALL nGetAngle(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedType(env, lua, index, Type::Angle) ? components(env, lua->GetAngle(index)) : nullptr;
}

static jint JNICALL nObjLen(JNIEnv *env, jobject, jlong ptr, jint index) {
    auto *lua = checkedLua(env, ptr);
    return checkedIndex(env, lua, index) ? lua->ObjLen(index) : 0;
}

bool registerValues(JNIEnv *env, jclass cls) {
    JNINativeMethod methods[] = {
        NATIVE("getType", "(JI)I", nGetType),
        NATIVE("getTypeName", "(JI)Ljava/lang/String;", nGetTypeName),
        NATIVE("pushNil", "(J)V", nPushNil),
        NATIVE("pushBool", "(JZ)V", nPushBool),
        NATIVE("getBool", "(JI)Z", nGetBool),
        NATIVE("pushNumber", "(JD)V", nPushNumber),
        NATIVE("getNumber", "(JI)D", nGetNumber),
        NATIVE("pushString", "(J[B)V", nPushString),
        NATIVE("getString", "(JI)[B", nGetString),
        NATIVE("pushVector", "(JFFF)V", nPushVector),
        NATIVE("getVector", "(JI)[F", nGetVector),
        NATIVE("pushAngle", "(JFFF)V", nPushAngle),
        NATIVE("getAngle", "(JI)[F", nGetAngle),
        NATIVE("objLen", "(JI)I", nObjLen),
    };
    return env->RegisterNatives(cls, methods, sizeof(methods) / sizeof(methods[0])) == JNI_OK;
}
