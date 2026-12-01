#include "bridge.hpp"

#include <cstdio>

JavaVM *vm = nullptr;
JNIEnv *mainEnv = nullptr;
jclass runtime = nullptr;
jmethodID openMethod = nullptr;
jmethodID callbackMethod = nullptr;
jmethodID closeMethod = nullptr;
ILuaBase *activeLua = nullptr;
lua_State *currentState = nullptr;

std::atomic<std::thread::id> ownerThread{std::thread::id{}};
std::atomic<bool> poisoned{false};
unsigned javaDepth = 0;

int nextId = 1;
int currentCallbackId = 0;
std::map<int, CallbackRef> references;
std::set<int> valueRefs;
std::set<int> customTypes;
std::map<int, UserToken> userTokens;
int userdataTableRef = -1;

bool isOwnerThread() {
    return ownerThread.load(std::memory_order_acquire) == std::this_thread::get_id();
}

ILuaBase *checkedLua(JNIEnv *env, jlong ptr) {
    if (isOwnerThread() && !poisoned.load(std::memory_order_relaxed) && javaDepth && env == mainEnv && activeLua &&
        currentState && ptr == static_cast<jlong>(reinterpret_cast<uintptr_t>(activeLua))) {
        activeLua->SetState(currentState);
        return activeLua;
    }

    auto ex = env->FindClass("java/lang/IllegalStateException");
    if (ex) {
        env->ThrowNew(ex, "Inactive Lua realm or wrong native thread");
        env->DeleteLocalRef(ex);
    }
    return nullptr;
}

jlong address(ILuaBase *ptr) {
    return static_cast<jlong>(reinterpret_cast<uintptr_t>(ptr));
}

bool valid(ILuaBase *l, int index) {
    const int top = l->Top();
    return index != 0 && index >= -top && index <= top;
}

void trim(ILuaBase *l, int top) {
    if (l->Top() > top) l->Pop(l->Top() - top);
}

bool javaException(JNIEnv *env) {
    if (!env->ExceptionCheck()) return false;
    env->ExceptionDescribe();
    env->ExceptionClear();
    return true;
}

bool bytes(JNIEnv *env, jbyteArray array, std::string &result) {
    if (!array) return false;
    const jsize size = env->GetArrayLength(array);
    result.resize(static_cast<size_t>(size));
    if (size) env->GetByteArrayRegion(array, 0, size, reinterpret_cast<jbyte *>(result.data()));
    return !env->ExceptionCheck();
}

int absolute(ILuaBase *lua, int index) {
    return index > 0 ? index : lua->Top() + index + 1;
}

static void throwJava(JNIEnv *env, const char *type, const char *message) {
    if (env->ExceptionCheck()) return;

    auto cls = env->FindClass(type);
    if (cls) {
        env->ThrowNew(cls, message);
        env->DeleteLocalRef(cls);
    }
}

void argumentError(JNIEnv *env, const char *message) {
    throwJava(env, "java/lang/IllegalArgumentException", message);
}

void stateError(JNIEnv *env, const char *message) {
    throwJava(env, "java/lang/IllegalStateException", message);
}

bool checkedIndex(JNIEnv *env, ILuaBase *lua, int index) {
    if (!lua) return false;
    if (valid(lua, index)) return true;

    argumentError(env, "Invalid Lua stack index");
    return false;
}

bool checkedType(JNIEnv *env, ILuaBase *lua, int index, int type) {
    if (!checkedIndex(env, lua, index)) return false;
    if (lua->IsType(index, type)) return true;

    argumentError(env, "Unexpected Lua value type");
    return false;
}

bool protectedCall(JNIEnv *env, ILuaBase *lua, int args, int results) {
    const int status = lua->PCall(args, results, 0);
    if (currentState) lua->SetState(currentState);
    if (status == 0) return true;

    char message[512] = "Protected Lua operation failed";
    if (lua->IsType(-1, Type::String)) {
        unsigned int length = 0;
        const char *error = lua->GetString(-1, &length);
        if (error && length) {
            const unsigned int limit = length < sizeof(message) - 1 ? length : sizeof(message) - 1;
            for (unsigned int i = 0; i < limit; ++i) {
                const unsigned char ch = static_cast<unsigned char>(error[i]);
                message[i] = ch >= 32 && ch < 127 ? static_cast<char>(ch) : '?';
            }
            message[limit] = '\0';
        }
    }

    lua->Pop();
    stateError(env, message);
    return false;
}

void clearResources(ILuaBase *lua) {
    for (const auto &entry: references) {
        if (entry.second.reference >= 0) lua->ReferenceFree(entry.second.reference);
    }

    for (int ref: valueRefs) lua->ReferenceFree(ref);

    for (const auto &entry: userTokens) {
        lua->ReferencePush(entry.second.reference);
        lua->SetUserType(-1, nullptr);
        lua->Pop();
        lua->ReferenceFree(entry.second.reference);
    }

    if (userdataTableRef >= 0) lua->ReferenceFree(userdataTableRef);
    userdataTableRef = -1;

    references.clear();
    valueRefs.clear();
    customTypes.clear();
    userTokens.clear();
    currentCallbackId = 0;
}
