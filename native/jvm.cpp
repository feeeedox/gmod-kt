#include "bridge.hpp"

#include <clocale>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <dlfcn.h>
#include <filesystem>
#include <vector>

namespace fs = std::filesystem;
static bool jvmAttempted = false;

bool fail(const char *message) {
    std::fprintf(stderr, "[gmod-kt] %s\n", message);
    return false;
}

void startupTrace(const char *step) {
    std::fprintf(stderr, "[gmod-kt] startup: %s\n", step);
    std::fflush(stderr);
}

bool ensureNumericLocale() {
    const char *name = std::setlocale(LC_NUMERIC, nullptr);
    if (name && (std::strcmp(name, "C") == 0 || std::strcmp(name, "POSIX") == 0 ||
                 std::strcmp(name, "C.UTF-8") == 0 || std::strcmp(name, "C.utf8") == 0))
        return true;
    std::fprintf(stderr, "[gmod-kt] native LC_NUMERIC=%s; restoring C (decimal point)\n",
                 name ? name : "<unknown>");
    std::fflush(stderr);
    if (!std::setlocale(LC_NUMERIC, "C"))
        return fail("Cannot restore native LC_NUMERIC=C");
    return true;
}

bool initializeJvm() {
    if (vm) {
        return mainEnv && runtime && openMethod && callbackMethod && closeMethod &&
               isOwnerThread();
    }

    if (jvmAttempted) return fail("JVM startup already attempted; restart server");

    startupTrace("resolve module path and classpath");
    Dl_info info{};
    if (!dladdr(reinterpret_cast<void *>(&initializeJvm), &info) || !info.dli_fname)
        return fail("Cannot locate the GMod core DLL");

    std::error_code ec;
    const auto path = fs::canonical(info.dli_fname, ec);
    if (ec) return fail("Cannot resolve the GMod core DLL path");
    const auto kotlinHome = path.parent_path().parent_path().parent_path() / "kotlin";
    const auto coreDir = kotlinHome / "core";
    const auto coreJar = coreDir / "gmod-kt-core.jar";
    if (!fs::is_regular_file(coreJar, ec)) return fail("Missing kotlin/core/gmod-kt-core.jar");

    std::string classpath = coreJar.string();
    fs::directory_iterator files(coreDir, ec);
    if (ec) return fail("Could not read kotlin/core");

    for (auto end = fs::directory_iterator(); files != end; files.increment(ec)) {
        if (ec) return fail("Could not enumerate Kotlin runtime jars");
        const auto item = files->path();
        if (item != coreJar && item.extension() == ".jar") classpath += ":" + item.string();
    }

    if (ec) return fail("Could not enumerate Kotlin runtime jars");

    fs::path javaHome;
    const char *custom = std::getenv("GMOD_JAVA_HOME");
    const char *standard = std::getenv("JAVA_HOME");
    if (custom && *custom) javaHome = custom;
    else if (fs::is_regular_file(kotlinHome / "runtime/lib/server/libjvm.so", ec))
        javaHome = kotlinHome / "runtime";
    else if (standard && *standard) javaHome = standard;
    else return fail("Set GMOD_JAVA_HOME to a Java 21+ runtime matching server architecture or install kotlin/runtime");

    const auto jvmPath = javaHome / "lib/server/libjvm.so";
    std::fprintf(stderr, "[gmod-kt] startup: dlopen %s (%zu-bit host)\n",
                 jvmPath.c_str(), sizeof(void *) * 8);
    std::fflush(stderr);
    void *library = dlopen(jvmPath.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!library) return fail(dlerror());

    startupTrace("libjvm loaded; resolve JNI_CreateJavaVM");
    using CreateVm = jint (JNICALL *)(JavaVM **, void **, void *);
    auto create = reinterpret_cast<CreateVm>(dlsym(library, "JNI_CreateJavaVM"));
    if (!create) return fail("JNI_CreateJavaVM was not found");

    std::vector<std::string> options = {
        "-Djava.class.path=" + classpath,
        "-Dgmod.kotlin.home=" + kotlinHome.string(),
        "-Xrs",
        "-XX:ThreadStackSize=0",
        "-Xmx256m"
    };

    if (const char *heap = std::getenv("GMOD_JVM_XMX"); heap && *heap)
        options.back() = std::string("-Xmx") + heap;

    if (const char *check = std::getenv("GMOD_JVM_CHECK_JNI"); check && std::string(check) == "1")
        options.emplace_back("-Xcheck:jni");

    std::vector<JavaVMOption> vmOptions;
    for (auto &opt: options) vmOptions.push_back({opt.data(), nullptr});

    JavaVMInitArgs args{};
    args.version = JNI_VERSION_1_8;
    args.nOptions = static_cast<jint>(vmOptions.size());
    args.options = vmOptions.data();
    args.ignoreUnrecognized = JNI_FALSE;

    jvmAttempted = true;
    startupTrace("JNI_CreateJavaVM on engine thread (ThreadStackSize=0)");
    void *rawEnv = nullptr;
    const jint status = create(&vm, &rawEnv, &args);

    if (!ensureNumericLocale()) return false;
    if (status != JNI_OK || !vm || !rawEnv) {
        std::fprintf(stderr, "[gmod-kt] JNI_CreateJavaVM failed (%d). Restart server.\n", status);
        std::fflush(stderr);
        return false;
    }
    mainEnv = static_cast<JNIEnv *>(rawEnv);
    startupTrace("JVM created; resolve NativeBridge");

    auto bridge = mainEnv->FindClass("gmod/internal/NativeBridge");
    if (javaException(mainEnv) || !bridge) return fail("NativeBridge not found");

    startupTrace("RegisterNatives");
    const bool registered = registerStack(mainEnv, bridge) &&
                            registerValues(mainEnv, bridge) &&
                            registerTables(mainEnv, bridge) &&
                            registerFunctions(mainEnv, bridge) &&
                            registerResources(mainEnv, bridge);

    mainEnv->DeleteLocalRef(bridge);
    if (javaException(mainEnv) || !registered) return fail("RegisterNatives failed");

    startupTrace("resolve Runtime");
    auto cls = mainEnv->FindClass("gmod/internal/Runtime");
    if (javaException(mainEnv) || !cls) return fail("Kotlin Runtime not found");
    runtime = static_cast<jclass>(mainEnv->NewGlobalRef(cls));
    mainEnv->DeleteLocalRef(cls);
    if (javaException(mainEnv) || !runtime) return fail("Cannot keep Runtime class");

    startupTrace("resolve Runtime methods");
    openMethod = mainEnv->GetStaticMethodID(runtime, "open", "(J)I");
    if (javaException(mainEnv) || !openMethod) return fail("Runtime.open not found");
    callbackMethod = mainEnv->GetStaticMethodID(runtime, "callback", "(JI)I");
    if (javaException(mainEnv) || !callbackMethod) return fail("Runtime.callback not found");
    closeMethod = mainEnv->GetStaticMethodID(runtime, "close", "(J)I");
    if (javaException(mainEnv) || !closeMethod) return fail("Runtime.close not found");

    if (!ensureNumericLocale()) return false;
    std::fprintf(stderr, "[gmod-kt] Embedded JVM started\n");
    return true;
}
