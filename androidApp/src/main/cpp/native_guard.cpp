#include <jni.h>
#include <string>
#include <array>
#include <fstream>
#include <cstdlib>
#include <cstdint>
#include <unistd.h>
#include <sys/socket.h>
#include <sys/time.h>
#include <netinet/in.h>
#include <arpa/inet.h>

namespace {

// Compile-time XOR string obfuscator (defeats `strings` and simple static AI scans)
template <size_t N, uint8_t K>
struct XorStr {
    std::array<char, N> data{};
    constexpr explicit XorStr(const char (&str)[N]) {
        for (size_t i = 0; i < N; ++i) {
            data[i] = static_cast<char>(str[i] ^ static_cast<char>(K + (i * 13u)));
        }
    }
    std::string decode() const {
        std::string out(N - 1, '\0');
        for (size_t i = 0; i < N - 1; ++i) {
            out[i] = static_cast<char>(data[i] ^ static_cast<char>(K + (i * 13u)));
        }
        return out;
    }
};

constexpr jint FLAG_DEBUGGER   = 1 << 0;
constexpr jint FLAG_FRIDA_PORT = 1 << 1;
constexpr jint FLAG_FRIDA_MAPS = 1 << 2;
constexpr jint FLAG_ROOT       = 1 << 3;
constexpr jint FLAG_BAD_SIG    = 1 << 4;

bool isTracerAttached() {
    static constexpr XorStr<18, 0x5A> kStatus("/proc/self/status");
    static constexpr XorStr<11, 0x33> kTracer("TracerPid:");
    std::ifstream file(kStatus.decode());
    if (!file.is_open()) return false;
    std::string line;
    const std::string needle = kTracer.decode();
    while (std::getline(file, line)) {
        if (line.rfind(needle, 0) == 0) {
            const int pid = std::atoi(line.c_str() + needle.size());
            return pid != 0;
        }
    }
    return false;
}

bool isFridaPortOpen() {
    const int ports[] = {27042, 27043};
    for (int port : ports) {
        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) continue;
        struct timeval tv{0, 50000}; // 50ms timeout
        setsockopt(sock, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));
        setsockopt(sock, SOL_SOCKET, SO_SNDTIMEO, &tv, sizeof(tv));

        sockaddr_in addr{};
        addr.sin_family = AF_INET;
        addr.sin_port = htons(static_cast<uint16_t>(port));
        inet_pton(AF_INET, "127.0.0.1", &addr.sin_addr);

        const int res = connect(sock, reinterpret_cast<sockaddr*>(&addr), sizeof(addr));
        close(sock);
        if (res == 0) return true;
    }
    return false;
}

bool isFridaInMaps() {
    static constexpr XorStr<16, 0x71> kMaps("/proc/self/maps");
    static constexpr XorStr<12, 0x42> kAgent("frida-agent");
    static constexpr XorStr<13, 0x19> kGadget("frida-gadget");
    static constexpr XorStr<12, 0x67> kGum("gum-js-loop");
    std::ifstream file(kMaps.decode());
    if (!file.is_open()) return false;
    std::string line;
    const std::string a = kAgent.decode();
    const std::string g = kGadget.decode();
    const std::string j = kGum.decode();
    while (std::getline(file, line)) {
        if (line.find(a) != std::string::npos ||
            line.find(g) != std::string::npos ||
            line.find(j) != std::string::npos) {
            return true;
        }
    }
    return false;
}

bool isRooted() {
    static constexpr XorStr<15, 0x22> p1("/system/bin/su");
    static constexpr XorStr<16, 0x23> p2("/system/xbin/su");
    static constexpr XorStr<9, 0x24>  p3("/sbin/su");
    static constexpr XorStr<20, 0x25> p4("/data/local/xbin/su");
    static constexpr XorStr<19, 0x26> p5("/data/local/bin/su");
    const std::string paths[] = {p1.decode(), p2.decode(), p3.decode(), p4.decode(), p5.decode()};
    for (const auto& p : paths) {
        if (access(p.c_str(), F_OK) == 0) return true;
    }
    return false;
}

jint checkIntegrityImpl(JNIEnv* /*env*/, jclass /*clazz*/, jboolean signatureValid) {
    jint flags = 0;
    if (isTracerAttached()) flags |= FLAG_DEBUGGER;
    if (isFridaPortOpen())  flags |= FLAG_FRIDA_PORT;
    if (isFridaInMaps())    flags |= FLAG_FRIDA_MAPS;
    if (isRooted())         flags |= FLAG_ROOT;
    if (!signatureValid)    flags |= FLAG_BAD_SIG;
    return flags;
}

} // namespace

// Register JNI methods dynamically so no Java_* symbol names appear in the .so export table
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /*reserved*/) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK || env == nullptr) {
        return JNI_ERR;
    }
    static constexpr XorStr<42, 0x6D> kClass("pushkar/chorus/music/security/NativeGuard");
    static constexpr XorStr<21, 0x4A> kMethod("nativeIntegrityFlags");
    static constexpr XorStr<5, 0x1F>  kSig("(Z)I");

    jclass cls = env->FindClass(kClass.decode().c_str());
    if (cls == nullptr) return JNI_ERR;

    const std::string methodName = kMethod.decode();
    const std::string methodSig = kSig.decode();
    JNINativeMethod methods[] = {
        {
            const_cast<char*>(methodName.c_str()),
            const_cast<char*>(methodSig.c_str()),
            reinterpret_cast<void*>(checkIntegrityImpl)
        }
    };
    if (env->RegisterNatives(cls, methods, 1) != JNI_OK) {
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
