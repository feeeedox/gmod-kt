#pragma once

#include <GarrysMod/Lua/Interface.h>
#include <jni.h>

#include <atomic>
#include <cstdint>
#include <map>
#include <set>
#include <string>
#include <thread>

using namespace GarrysMod::Lua;

struct CallbackRef {
    int reference;
    int upvalues;
};

extern JavaVM *vm;
extern JNIEnv *mainEnv;
extern jclass runtime;
extern jmethodID openMethod, callbackMethod, closeMethod;
extern ILuaBase *activeLua;
extern lua_State *currentState;

struct StateFrame {
    ILuaBase *lua;
    lua_State *previous;

    explicit StateFrame(lua_State *state) : lua(state->luabase), previous(currentState) {
        currentState = state;
        lua->SetState(state);
    }

    ~StateFrame() {
        currentState = previous;
        if (previous && previous->luabase == lua) lua->SetState(previous);
    }
};

extern std::atomic<std::thread::id> ownerThread;
extern std::atomic<bool> poisoned;
extern unsigned javaDepth;

constexpr unsigned maxJavaDepth = 32;
constexpr int firstUpvalue = -10003;

struct JavaFrame {
    JavaFrame() { ++javaDepth; }
    ~JavaFrame() { --javaDepth; }
};

extern int nextId;
extern int currentCallbackId;
extern std::map<int, CallbackRef> references;
extern std::set<int> valueRefs;
extern std::set<int> customTypes;

struct UserToken {
    int type;
    int reference;
};

extern std::map<int, UserToken> userTokens;
extern int userdataTableRef;

bool isOwnerThread();

ILuaBase *checkedLua(JNIEnv *env, jlong ptr);

jlong address(ILuaBase * lua);

bool valid(ILuaBase *lua, int index);

int absolute(ILuaBase *lua, int index);

void trim(ILuaBase *lua, int top);

bool javaException(JNIEnv * env);

bool bytes(JNIEnv *env, jbyteArray array, std::string &result);

void argumentError(JNIEnv *env, const char *message);

void stateError(JNIEnv *env, const char *message);

bool checkedIndex(JNIEnv *env, ILuaBase *lua, int index);

bool checkedType(JNIEnv *env, ILuaBase *lua, int index, int type);

bool protectedCall(JNIEnv *env, ILuaBase *lua, int args, int results);

void clearResources(ILuaBase * lua);

bool fail(const char *message);

void startupTrace(const char *step);

bool ensureNumericLocale();

bool initializeJvm();

bool registerStack(JNIEnv *, jclass);

bool registerValues(JNIEnv *, jclass);

bool registerTables(JNIEnv *, jclass);

bool registerFunctions(JNIEnv *, jclass);

bool registerResources(JNIEnv *, jclass);

#define NATIVE(name, sig, func) {const_cast<char*>(name), const_cast<char*>(sig), reinterpret_cast<void*>(func)}
