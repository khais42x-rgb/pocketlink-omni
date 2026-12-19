#include "Emulator.h"
#include "LinkTransport.h"

#include <android/log.h>
#include <poll.h>
#include <unistd.h>

#include <algorithm>
#include <cerrno>
#include <chrono>
#include <cmath>
#include <csignal>
#include <cstdarg>
#include <cstdio>
#include <cstring>

#include <mgba/core/cheats.h>
#include <mgba/core/config.h>
#include <mgba/core/log.h>
#include <mgba/core/serialize.h>
#include <mgba/gb/interface.h>
#include <mgba/gba/interface.h>
#include <mgba/internal/gba/gba.h>
#include <mgba/internal/gba/cart/ereader.h>
#include <mgba-util/vfs.h>

namespace {

constexpr const char* kTag = "aGBA";
constexpr unsigned kVideoStride = 256;
constexpr unsigned kVideoRows = 256;
constexpr uint32_t kOpaqueAlpha = 0xFF000000u;
constexpr size_t kOutputCapacity = 8192;
constexpr float kTiltScale = 3.0e8f;
constexpr float kGyroScale = 5.5e8f;
constexpr float kGravity = 9.80665f;
constexpr int32_t kLockstepSliceCycles = 4096;
constexpr int32_t kLinkActiveSliceCycles = 512;
constexpr int32_t kRemoteLinkSliceCycles = 8192;
constexpr int32_t kRemoteRfuSliceCycles = 35112;

int64_t nowNanos() {
    return std::chrono::duration_cast<std::chrono::nanoseconds>(
               std::chrono::steady_clock::now().time_since_epoch()).count();
}

bool shouldLogThrottled(std::atomic<uint32_t>& counter, std::atomic<int64_t>& lastNs) {
    const uint32_t count = counter.fetch_add(1, std::memory_order_relaxed);
    const int64_t now = nowNanos();
    const int64_t prev = lastNs.load(std::memory_order_relaxed);
    if (count >= 5 && (now - prev) < 5000000000LL) {
        return false;
    }
    lastNs.store(now, std::memory_order_relaxed);
    return true;
}

void logToAndroid(struct mLogger*, int category, enum mLogLevel level, const char* format, va_list args) {
    int priority;
    switch (level) {
    case mLOG_FATAL: {
        static std::atomic<uint32_t> fatalCount{0};
        static std::atomic<int64_t> lastFatalNs{0};
        if (!shouldLogThrottled(fatalCount, lastFatalNs)) {
            return;
        }
        priority = ANDROID_LOG_FATAL;
        break;
    }
    case mLOG_ERROR: {
        static std::atomic<uint32_t> errorCount{0};
        static std::atomic<int64_t> lastErrorNs{0};
        if (!shouldLogThrottled(errorCount, lastErrorNs)) {
            return;
        }
        priority = ANDROID_LOG_ERROR;
        break;
    }
    case mLOG_WARN: {
        static std::atomic<uint32_t> warnCount{0};
        static std::atomic<int64_t> lastWarnNs{0};
        if (!shouldLogThrottled(warnCount, lastWarnNs)) {
            return;
        }
        priority = ANDROID_LOG_WARN;
        break;
    }
    default:
        return;
    }
    char message[512];
    vsnprintf(message, sizeof(message), format, args);
    __android_log_print(priority, kTag, "%s: %s", mLogCategoryName(category), message);
}

struct mLogger gLogger = {logToAndroid, nullptr};

float clampf(float v, float lo, float hi) {
    return std::min(hi, std::max(lo, v));
}

}  // namespace

Emulator& Emulator::instance() {
    static Emulator emulator;
    return emulator;
}

Emulator::Emulator() {
    signal(SIGPIPE, SIG_IGN);
    memset(&outputBuffer, 0, sizeof(outputBuffer));
    memset(&resampler, 0, sizeof(resampler));
    memset(&rewindContext, 0, sizeof(rewindContext));
    sliceEvent0.callback = onSliceInterrupt;
    sliceEvent0.name = "Lockstep Slice P1";
    sliceEvent0.priority = 0xFF;
    sliceEvent1.callback = onSliceInterrupt;
    sliceEvent1.name = "Lockstep Slice P2";
    sliceEvent1.priority = 0xFF;
    mLogSetDefaultLogger(&gLogger);
}

void Emulator::onSliceInterrupt(struct mTiming* timing, void* context, uint32_t) {
    if (context) {
        static_cast<struct GBA*>(context)->earlyExit = true;
    }
    mTimingInterrupt(timing);
}

void Emulator::setOption(const std::string& key, const std::string& value) {
    options[key] = value;
}

int Emulator::intOption(const char* key, int fallback) const {
    auto it = options.find(key);
    if (it == options.end() || it->second.empty()) {
        return fallback;
    }
    return atoi(it->second.c_str());
}

std::string Emulator::stringOption(const char* key) const {
    auto it = options.find(key);
    return it == options.end() ? std::string() : it->second;
}

bool Emulator::isLoaded() const {
    std::lock_guard<std::mutex> lock(coreMutex);
    return core != nullptr;
}

int Emulator::platform() const {
    std::lock_guard<std::mutex> lock(coreMutex);
    if (!core) {
        return -1;
    }
    return core->platform(core) == mPLATFORM_GBA ? kPlatformGba : kPlatformGb;
}

struct mCore* Emulator::activeCore() const {
    return (core2 && activePlayer.load() == 1) ? core2 : core;
}

int Emulator::loadSingleCore(int romFd, int patchFd, const std::string& savePath,
                             std::vector<mColor>& vbuf, struct mCore** outCore) {
    struct VFile* rom = VFileFromFD(romFd);
    if (!rom) {
        close(romFd);
        if (patchFd >= 0) {
            close(patchFd);
        }
        return kRomInvalid;
    }
    struct mCore* candidate = mCoreFindVF(rom);
    if (!candidate) {
        rom->close(rom);
        if (patchFd >= 0) {
            close(patchFd);
        }
        return kRomInvalid;
    }

    mCoreInitConfig(candidate, "agba");
    if (!candidate->init(candidate)) {
        rom->close(rom);
        if (patchFd >= 0) {
            close(patchFd);
        }
        candidate->deinit(candidate);
        return kCoreFailed;
    }

    vbuf.assign(static_cast<size_t>(kVideoStride) * kVideoRows, 0xFF000000u);
    candidate->setVideoBuffer(candidate, vbuf.data(), kVideoStride);
    candidate->setAudioBufferSize(candidate, 2048);

    configureCore(candidate);

    if (!candidate->loadROM(candidate, rom)) {
        rom->close(rom);
        if (patchFd >= 0) {
            close(patchFd);
        }
        mCoreConfigDeinit(&candidate->config);
        candidate->deinit(candidate);
        return kRomInvalid;
    }

    if (!savePath.empty()) {
        struct VFile* save = VFileOpen(savePath.c_str(), O_CREAT | O_RDWR);
        if (save) {
            candidate->loadSave(candidate, save);
        }
    }
    if (patchFd >= 0) {
        struct VFile* patch = VFileFromFD(patchFd);
        if (patch) {
            if (!candidate->loadPatch(candidate, patch)) {
                __android_log_print(ANDROID_LOG_WARN, kTag, "Patch rejected");
            }
            patch->close(patch);
        }
    }

    *outCore = candidate;
    return kOk;
}

void Emulator::unloadSingleCore(struct mCore*& target) {
    if (!target) {
        return;
    }
    target->unloadROM(target);
    mCoreConfigDeinit(&target->config);
    target->deinit(target);
    target = nullptr;
}

void Emulator::stopWorkerAndJoinLocked() {
    {
        std::lock_guard<std::mutex> lock(controlMutex);
        quit = true;
        paused = false;
    }
    controlCv.notify_all();
    if (worker.joinable()) {
        worker.join();
    }
    {
        std::lock_guard<std::mutex> lock(controlMutex);
        started = false;
    }
}

void Emulator::startWorkerLocked(bool startPaused) {
    if (!core || worker.joinable()) {
        return;
    }
    {
        std::lock_guard<std::mutex> lock(controlMutex);
        quit = false;
        paused = startPaused;
        resyncClock.store(true, std::memory_order_relaxed);
        started = true;
    }
    audio.setMinimumBuffer(intOption("audioBuffer", 2048));
    {
        std::lock_guard<std::mutex> alock(audioMutex);
        if (!audio.isOpen()) {
            if (audio.open() && !startPaused) {
                audio.start();
            }
        } else {
            if (startPaused) {
                audio.pause();
            } else {
                audio.start();
            }
        }
    }
    worker = std::thread(&Emulator::loop, this);
}

void Emulator::shutdownLocked() {
    stopWorkerAndJoinLocked();
    {
        std::lock_guard<std::mutex> alock(audioMutex);
        audio.close();
    }
    {
        std::lock_guard<std::mutex> lock(coreMutex);
        if (!core && !core2) {
            localLink.reset();
            std::lock_guard<std::mutex> clock(controlMutex);
            quit = false;
            paused = true;
            started = false;
            return;
        }
        if (rewindActive) {
            mCoreRewindContextDeinit(&rewindContext);
            rewindActive = false;
        }
        if (audioPrepared) {
            mAudioResamplerDeinit(&resampler);
            mAudioBufferDeinit(&outputBuffer);
            audioPrepared = false;
        }
        unloadSingleCore(core2);
        unloadSingleCore(core);
        remoteLink = nullptr;
        localLink.reset();
        videoBuffer2.clear();
        activePlayer = 0;
    }
    std::lock_guard<std::mutex> clock(controlMutex);
    quit = false;
    paused = true;
    started = false;
}

int Emulator::load(int romFd, int patchFd, const std::string& savePath) {
    std::lock_guard<std::mutex> lifeLock(lifecycleMutex);
    shutdownLocked();

    std::lock_guard<std::mutex> lock(coreMutex);
    int status = loadSingleCore(romFd, patchFd, savePath, videoBuffer, &core);
    if (status != kOk) {
        return status;
    }
    frontBuffer.assign(static_cast<size_t>(kVideoStride) * kVideoRows * 4, 0);

    attachPeripherals(core, true);
    applyGbPaletteLocked(stringOption("gbPalette"));
    core->reset(core);

    mAudioBufferInit(&outputBuffer, kOutputCapacity, 2);
    mAudioResamplerInit(&resampler, mINTERPOLATOR_SINC);
    mAudioResamplerSetDestination(&resampler, &outputBuffer, AudioOutput::kSampleRate);
    audioScratch.assign(kOutputCapacity * 2, 0);
    audioPrepared = true;

    int rewindSeconds = intOption("rewindSeconds", 0);
    rewindActive = rewindSeconds > 0;
    rewindInterval = std::max(1, intOption("rewindInterval", 1));
    if (rewindActive) {
        size_t entries = static_cast<size_t>(rewindSeconds) * 60 / rewindInterval;
        mCoreRewindContextInit(&rewindContext, std::max<size_t>(entries, 1), false);
        rewindContext.rewindFrameCounter = 0;
    }
    rewindEmpty = false;

    activePlayer = 0;
    frameId = 0;
    consumedFrameId = 0;
    frameWidth = 0;
    frameHeight = 0;
    keys = 0;
    fastForward = false;
    rewinding = false;
    rumble = 0.f;
    return kOk;
}

int Emulator::loadLocal(int romFd1, int patchFd1, const std::string& savePath1,
                        int romFd2, int patchFd2, const std::string& savePath2) {
    std::lock_guard<std::mutex> lifeLock(lifecycleMutex);
    shutdownLocked();

    std::lock_guard<std::mutex> lock(coreMutex);
    int status = loadSingleCore(romFd1, patchFd1, savePath1, videoBuffer, &core);
    if (status != kOk) {
        close(romFd2);
        if (patchFd2 >= 0) {
            close(patchFd2);
        }
        return status;
    }

    int status2 = loadSingleCore(romFd2, patchFd2, savePath2, videoBuffer2, &core2);
    if (status2 != kOk) {
        unloadSingleCore(core);
        return status2;
    }

    if (core->platform(core) != mPLATFORM_GBA || core2->platform(core2) != mPLATFORM_GBA) {
        unloadSingleCore(core2);
        unloadSingleCore(core);
        return kCoreFailed;
    }

    frontBuffer.assign(static_cast<size_t>(kVideoStride) * kVideoRows * 4, 0);

    localLink = std::make_unique<LocalLinkDriver>();
    attachPeripherals(core, true);
    attachPeripherals(core2, false);
    core->setPeripheral(core, mPERIPH_GBA_LINK_PORT, localLink->driver(0));
    core2->setPeripheral(core2, mPERIPH_GBA_LINK_PORT, localLink->driver(1));

    core->reset(core);
    core2->reset(core2);

    mAudioBufferInit(&outputBuffer, kOutputCapacity, 2);
    mAudioResamplerInit(&resampler, mINTERPOLATOR_SINC);
    mAudioResamplerSetDestination(&resampler, &outputBuffer, AudioOutput::kSampleRate);
    audioScratch.assign(kOutputCapacity * 2, 0);
    audioPrepared = true;

    rewindActive = false;
    rewindEmpty = false;

    activePlayer = 0;
    frameId = 0;
    consumedFrameId = 0;
    frameWidth = 0;
    frameHeight = 0;
    keys = 0;
    fastForward = false;
    rewinding = false;
    rumble = 0.f;
    return kOk;
}

int Emulator::loadPlayer2(int romFd, int patchFd, const std::string& savePath) {
    std::lock_guard<std::mutex> lifeLock(lifecycleMutex);

    bool wasStarted = false;
    bool wasPaused = false;
    {
        std::lock_guard<std::mutex> clock(controlMutex);
        wasStarted = started || worker.joinable();
        wasPaused = paused;
    }

    if (wasStarted) {
        stopWorkerAndJoinLocked();
    }

    auto getCurrPaused = [this, wasPaused]() {
        std::lock_guard<std::mutex> clock(controlMutex);
        return paused;
    };

    std::lock_guard<std::mutex> lock(coreMutex);
    if (!core || core->platform(core) != mPLATFORM_GBA) {
        close(romFd);
        if (patchFd >= 0) {
            close(patchFd);
        }
        if (wasStarted) {
            startWorkerLocked(getCurrPaused());
        }
        return kCoreFailed;
    }

    unloadSingleCore(core2);
    videoBuffer2.clear();

    int status = loadSingleCore(romFd, patchFd, savePath, videoBuffer2, &core2);
    if (status != kOk) {
        if (wasStarted) {
            startWorkerLocked(getCurrPaused());
        }
        return status;
    }
    if (core2->platform(core2) != mPLATFORM_GBA) {
        unloadSingleCore(core2);
        videoBuffer2.clear();
        if (wasStarted) {
            startWorkerLocked(getCurrPaused());
        }
        return kCoreFailed;
    }

    if (!localLink) {
        localLink = std::make_unique<LocalLinkDriver>();
    }
    remoteLink = nullptr;
    attachPeripherals(core2, false);
    core->setPeripheral(core, mPERIPH_GBA_LINK_PORT, localLink->driver(0));
    core2->setPeripheral(core2, mPERIPH_GBA_LINK_PORT, localLink->driver(1));
    core2->reset(core2);
    resyncClock.store(true, std::memory_order_relaxed);

    if (wasStarted) {
        startWorkerLocked(getCurrPaused());
    }
    return kOk;
}

void Emulator::setActivePlayer(int slot) {
    std::lock_guard<std::mutex> lock(coreMutex);
    int clamped = (core2 && slot == 1) ? 1 : 0;
    activePlayer = clamped;
    resyncClock.store(true, std::memory_order_relaxed);
    if (core) {
        publishFrame();
    }
}

int Emulator::activePlayerSlot() const {
    return activePlayer.load();
}

bool Emulator::hasSecondPlayer() const {
    std::lock_guard<std::mutex> lock(coreMutex);
    return core2 != nullptr;
}

void Emulator::configureCore(struct mCore* target) {
    struct mCoreOptions opts = {};
    opts.useBios = intOption("useBios", 1) != 0;
    opts.skipBios = intOption("skipBios", 0) != 0;
    opts.frameskip = intOption("frameskip", 0);
    opts.volume = 0x100;
    opts.audioBuffers = 2048;
    opts.rewindEnable = false;

    const char* idle = "remove";
    std::string idleOption = stringOption("idleOptimization");
    if (idleOption == "ignore" || idleOption == "detect" || idleOption == "remove") {
        idle = idleOption.c_str();
    }
    mCoreConfigSetDefaultValue(&target->config, "idleOptimization", idle);
    mCoreConfigSetDefaultIntValue(&target->config, "sgb.borders", intOption("sgbBorders", 0));
    mCoreConfigSetDefaultIntValue(&target->config, "allowOpposingDirections", intOption("opposingDirections", 0));

    const char* biosKeys[][2] = {{"biosGba", "gba.bios"}, {"biosGb", "gb.bios"}, {"biosGbc", "gbc.bios"}};
    for (const auto& pair : biosKeys) {
        std::string path = stringOption(pair[0]);
        if (!path.empty()) {
            mCoreConfigSetDefaultValue(&target->config, pair[1], path.c_str());
        }
    }

    std::string model = stringOption("gbModel");
    if (!model.empty()) {
        mCoreConfigSetDefaultValue(&target->config, "gb.model", model.c_str());
        mCoreConfigSetDefaultValue(&target->config, "cgb.model", model.c_str());
    }

    mCoreConfigLoadDefaults(&target->config, &opts);
    mCoreLoadForeignConfig(target, &target->config);
}

void Emulator::attachPeripherals(struct mCore* target, bool isPrimary) {
    auto& rumbleInt = isPrimary ? rumbleIntegrator : rumbleIntegrator2;
    auto& rotSrc = isPrimary ? rotationSource : rotationSource2;
    auto& luxSrc = isPrimary ? luminanceSource : luminanceSource2;

    mRumbleIntegratorInit(&rumbleInt);
    rumbleInt.setRumble = onRumble;
    target->setPeripheral(target, mPERIPH_RUMBLE, &rumbleInt);

    memset(&rotSrc, 0, sizeof(rotSrc));
    rotSrc.sample = onRotationSample;
    rotSrc.readTiltX = onTiltX;
    rotSrc.readTiltY = onTiltY;
    rotSrc.readGyroZ = onGyroZ;
    target->setPeripheral(target, mPERIPH_ROTATION, &rotSrc);

    if (target->platform(target) == mPLATFORM_GBA) {
        luxSrc.sample = onLuxSample;
        luxSrc.readLuminance = onLuxRead;
        target->setPeripheral(target, mPERIPH_GBA_LUMINANCE, &luxSrc);

        if (isPrimary && !core2) {
            remoteLink = nullptr;
            const std::string linkMode = stringOption("linkMode");
            if (linkMode == "REMOTE" || linkMode == "ONLINE") {
                remoteLink = new LinkTransport(
                    stringOption("linkHost"),
                    intOption("linkPort", 42070),
                    stringOption("linkRoomCode"));
                target->setPeripheral(target, mPERIPH_GBA_LINK_PORT, remoteLink->driver());
            }
        }
    }
}

void Emulator::start() {
    std::lock_guard<std::mutex> lifeLock(lifecycleMutex);
    if (!core || started || worker.joinable()) {
        return;
    }
    startWorkerLocked(false);
}

void Emulator::shutdown() {
    std::lock_guard<std::mutex> lifeLock(lifecycleMutex);
    shutdownLocked();
}

void Emulator::setPaused(bool value) {
    std::lock_guard<std::mutex> lifeLock(lifecycleMutex);
    {
        std::lock_guard<std::mutex> lock(controlMutex);
        if (paused == value) {
            return;
        }
        paused = value;
        resyncClock.store(true, std::memory_order_relaxed);
    }
    if (value) {
        audio.pause();
    } else {
        audio.start();
    }
    controlCv.notify_all();
}

bool Emulator::isPaused() const {
    std::lock_guard<std::mutex> lock(controlMutex);
    return paused;
}

void Emulator::reset() {
    std::lock_guard<std::mutex> lock(coreMutex);
    if (core) {
        core->reset(core);
        if (core2) {
            core2->reset(core2);
        }
        if (rewindActive) {
            mCoreRewindContextDeinit(&rewindContext);
            mCoreRewindContextInit(&rewindContext, std::max<size_t>(1, static_cast<size_t>(intOption("rewindSeconds", 1)) * 60 / rewindInterval), false);
        }
    }
}

void Emulator::setKeys(uint32_t value) {
    keys = value;
}

void Emulator::setFastForward(bool enabled) {
    fastForward = enabled;
    resyncClock = true;
}

void Emulator::setRewinding(bool enabled) {
    rewinding = enabled;
    if (!enabled) {
        rewindEmpty = false;
    }
}

void Emulator::setSensors(float accelX, float accelY, float gyroZ) {
    tiltX = accelX;
    tiltY = accelY;
    gyro = gyroZ;
}

void Emulator::setLuxIndex(int index) {
    luxIndex = std::min(10, std::max(0, index));
    luxUseSensor = false;
}

void Emulator::setLuxSensor(float lux, bool useSensor) {
    luxSensor = lux;
    luxUseSensor = useSensor;
}

float Emulator::rumbleLevel() const {
    return rumble;
}

void Emulator::onRumble(struct mRumbleIntegrator*, float level) {
    instance().rumble = level;
}

void Emulator::onRotationSample(struct mRotationSource*) {}

int32_t Emulator::onTiltX(struct mRotationSource*) {
    Emulator& e = instance();
    float sensitivity = e.intOption("tiltSensitivity", 100) / 100.f;
    return static_cast<int32_t>(clampf(e.tiltX / kGravity * kTiltScale * sensitivity, -2.0e9f, 2.0e9f));
}

int32_t Emulator::onTiltY(struct mRotationSource*) {
    Emulator& e = instance();
    float sensitivity = e.intOption("tiltSensitivity", 100) / 100.f;
    return static_cast<int32_t>(clampf(-e.tiltY / kGravity * kTiltScale * sensitivity, -2.0e9f, 2.0e9f));
}

int32_t Emulator::onGyroZ(struct mRotationSource*) {
    Emulator& e = instance();
    float sensitivity = e.intOption("gyroSensitivity", 100) / 100.f;
    return static_cast<int32_t>(clampf(-e.gyro * kGyroScale * sensitivity, -2.0e9f, 2.0e9f));
}

void Emulator::onLuxSample(struct GBALuminanceSource*) {}

uint8_t Emulator::onLuxRead(struct GBALuminanceSource*) {
    Emulator& e = instance();
    int level;
    if (e.luxUseSensor) {
        level = static_cast<int>(cbrtf(std::max(0.f, e.luxSensor.load())) * 8.f);
        level = std::min(0xE9, level);
    } else {
        level = 0x16;
        int index = e.luxIndex;
        if (index > 0) {
            level += GBA_LUX_LEVELS[index - 1];
        }
    }
    return static_cast<uint8_t>(0xFF - level);
}

bool Emulator::saveState(const std::string& path) {
    std::lock_guard<std::mutex> lock(coreMutex);
    struct mCore* target = activeCore();
    if (!target) {
        return false;
    }
    struct VFile* vf = VFileOpen(path.c_str(), O_CREAT | O_TRUNC | O_RDWR);
    if (!vf) {
        return false;
    }
    bool ok = mCoreSaveStateNamed(target, vf, SAVESTATE_SAVEDATA | SAVESTATE_RTC);
    vf->close(vf);
    return ok;
}

bool Emulator::loadState(const std::string& path) {
    std::lock_guard<std::mutex> lock(coreMutex);
    struct mCore* target = activeCore();
    if (!target) {
        return false;
    }
    struct VFile* vf = VFileOpen(path.c_str(), O_RDONLY);
    if (!vf) {
        return false;
    }
    bool ok = mCoreLoadStateNamed(target, vf, SAVESTATE_SAVEDATA | SAVESTATE_RTC);
    vf->close(vf);
    if (ok && rewindActive && !core2) {
        mCoreRewindContextDeinit(&rewindContext);
        mCoreRewindContextInit(&rewindContext, std::max<size_t>(1, static_cast<size_t>(intOption("rewindSeconds", 1)) * 60 / rewindInterval), false);
    }
    return ok;
}

bool Emulator::loadSaveFile(const std::string& path) {
    std::lock_guard<std::mutex> lock(coreMutex);
    struct mCore* target = activeCore();
    if (!target || path.empty()) return false;
    struct VFile* save = VFileOpen(path.c_str(), O_RDONLY);
    if (!save) return false;
    target->loadSave(target, save);
    save->close(save);
    return true;
}

void Emulator::applyCheats(const std::vector<CheatEntry>& cheats) {
    std::lock_guard<std::mutex> lock(coreMutex);
    struct mCore* target = activeCore();
    if (!target) {
        return;
    }
    struct mCheatDevice* device = target->cheatDevice(target);
    if (!device) {
        return;
    }
    mCheatDeviceClear(device);
    for (const CheatEntry& entry : cheats) {
        struct mCheatSet* set = device->createSet(device, entry.name.c_str());
        size_t start = 0;
        while (start <= entry.code.size()) {
            size_t end = entry.code.find('\n', start);
            if (end == std::string::npos) {
                end = entry.code.size();
            }
            std::string line = entry.code.substr(start, end - start);
            line.erase(std::remove(line.begin(), line.end(), '\r'), line.end());
            if (line.find_first_not_of(" \t") != std::string::npos) {
                mCheatAddLine(set, line.c_str(), 0);
            }
            start = end + 1;
        }
        set->enabled = entry.enabled;
        mCheatAddSet(device, set);
    }
}

std::vector<std::string> Emulator::gbPaletteNames() {
    std::vector<std::string> names;
    const struct GBColorPreset* presets = nullptr;
    size_t count = GBColorPresetList(&presets);
    for (size_t i = 0; i < count; ++i) {
        names.emplace_back(presets[i].name);
    }
    return names;
}

bool Emulator::queueEReaderCard(const std::vector<uint8_t>& data) {
    if (data.empty()) return false;
    std::lock_guard<std::mutex> lock(coreMutex);
    struct mCore* target = activeCore();
    if (!target || target->platform(target) != mPLATFORM_GBA) return false;
    auto* gba = static_cast<struct GBA*>(target->board);
    if (!(gba->memory.hw.devices & HW_EREADER)) {
        GBACartEReaderInit(&gba->memory.ereader);
    }
    GBACartEReaderQueueCard(gba, data.data(), data.size());
    return true;
}

void Emulator::applyGbPaletteLocked(const std::string& name) {
    if (!core || name.empty() || core->platform(core) != mPLATFORM_GB) {
        return;
    }
    const struct GBColorPreset* presets = nullptr;
    size_t count = GBColorPresetList(&presets);
    for (size_t i = 0; i < count; ++i) {
        if (name != presets[i].name) {
            continue;
        }
        for (int c = 0; c < 12; ++c) {
            char key[16];
            snprintf(key, sizeof(key), "gb.pal[%d]", c);
            mCoreConfigSetUIntValue(&core->config, key, presets[i].colors[c] & 0xFFFFFF);
        }
        core->reloadConfigOption(core, "gb.pal", nullptr);
        return;
    }
}

void Emulator::applyGbPalette(const std::string& name) {
    std::lock_guard<std::mutex> lock(coreMutex);
    applyGbPaletteLocked(name);
}

int Emulator::readFrame(uint8_t* dst, size_t capacity, bool force) {
    std::lock_guard<std::mutex> lock(frameMutex);
    if (frameId == 0) {
        return 0;
    }
    size_t bytes = static_cast<size_t>(frameWidth) * frameHeight * 4;
    if (bytes > capacity) {
        return 0;
    }
    bool fresh = frameId != consumedFrameId;
    if (fresh || force) {
        memcpy(dst, frontBuffer.data(), bytes);
        consumedFrameId = frameId;
    }
    int packed = static_cast<int>((frameWidth << 16) | frameHeight);
    return (fresh || force) ? packed : -packed;
}

void Emulator::loop() {
    while (true) {
        {
            std::unique_lock<std::mutex> lock(controlMutex);
            controlCv.wait(lock, [this] { return quit || !paused; });
            if (quit) {
                break;
            }
        }
        bool ff = fastForward;
        bool rew = rewinding && rewindActive && !core2;
        bool skipFrame = rew && rewindEmpty;
        if (!skipFrame) {
            std::lock_guard<std::mutex> lock(coreMutex);
            runOneFrame(rew);
            publishFrame();
            pushAudio(ff || rew);
        } else {
            std::lock_guard<std::mutex> lock(coreMutex);
            publishFrame();
            pushAudio(true);
        }
        pace(ff || skipFrame, rew);
    }
}

uint32_t Emulator::stepCoreSlice(struct mCore* target, struct mTimingEvent* sliceEvent, int32_t maxCycles) {
    if (maxCycles <= 0) {
        return 0;
    }
    const uint32_t start = static_cast<uint32_t>(mTimingCurrentTime(target->timing));
    mTimingDeschedule(target->timing, sliceEvent);
    mTimingSchedule(target->timing, sliceEvent, maxCycles);
    target->runLoop(target);
    mTimingDeschedule(target->timing, sliceEvent);
    const uint32_t end = static_cast<uint32_t>(mTimingCurrentTime(target->timing));
    return end - start;
}

void Emulator::runLinkedFrame() {
    const uint32_t activeKeys = keys.load();
    const int active = activePlayer.load();
    core->setKeys(core, active == 0 ? activeKeys : 0);
    core2->setKeys(core2, active == 1 ? activeKeys : 0);

    auto* gba0 = static_cast<struct GBA*>(core->board);
    auto* gba1 = static_cast<struct GBA*>(core2->board);
    sliceEvent0.context = gba0;
    sliceEvent1.context = gba1;
    struct GBA* leadGba = active == 1 ? gba1 : gba0;
    const uint32_t targetFrame = leadGba->video.frameCounter + 1;
    const uint32_t maxFrameCycles = core->frameCycles(core) + 8192;

    uint64_t cycles0 = 0;
    uint64_t cycles1 = 0;
    const int32_t activeSlice = fastForward.load() ? 1024 : kLinkActiveSliceCycles;
    while (leadGba->video.frameCounter != targetFrame && std::min(cycles0, cycles1) < maxFrameCycles) {
        const int32_t sliceBudget =
            (gba0->sio.mode != GBA_SIO_GPIO || gba1->sio.mode != GBA_SIO_GPIO)
                ? activeSlice
                : kLockstepSliceCycles;
        uint32_t ran0 = stepCoreSlice(core, &sliceEvent0, sliceBudget);
        cycles0 += ran0 > 0 ? ran0 : 1;
        while (cycles1 < cycles0) {
            int32_t slice = static_cast<int32_t>(std::min<uint64_t>(cycles0 - cycles1, sliceBudget));
            uint32_t ran1 = stepCoreSlice(core2, &sliceEvent1, slice);
            cycles1 += ran1 > 0 ? ran1 : 1;
        }
    }
}

void Emulator::runOneFrame(bool rew) {
    if (core2) {
        runLinkedFrame();
        return;
    }
    core->setKeys(core, keys.load());
    if (remoteLink && !rew && core->platform(core) == mPLATFORM_GBA) {
        remoteLink->setFastForward(fastForward.load());
        remoteLink->poll();
        auto* gba = static_cast<struct GBA*>(core->board);
        if (gba->sio.mode == GBA_SIO_MULTI || gba->sio.mode == GBA_SIO_NORMAL_8 ||
            gba->sio.mode == GBA_SIO_NORMAL_32 || remoteLink->isRfuActive()) {
            static uint32_t diagFrames = 0;
            static uint32_t diagSlices = 0;
            static uint32_t diagPolls = 0;
            static uint64_t diagTotalUs = 0;
            static uint32_t diagMaxFrameUs = 0;
            static uint64_t diagPollTotalUs = 0;
            static uint32_t diagPollMaxUs = 0;
            static int64_t diagLastLogNs = 0;
            const int64_t frameStartNs = nowNanos();

            sliceEvent0.context = gba;
            const uint32_t targetFrame = gba->video.frameCounter + 1;
            const uint32_t maxFrameCycles = core->frameCycles(core) + 8192;
            const uint32_t pollIntervalCycles =
                remoteLink->isRfuActive() ? 16384u : static_cast<uint32_t>(kRemoteLinkSliceCycles);
            uint64_t ran = 0;
            uint32_t pollCycleAccum = 0;
            uint32_t frameSlices = 0;
            while (gba->video.frameCounter != targetFrame && ran < maxFrameCycles) {
                const int32_t sliceBudget =
                    remoteLink->isRfuActive() ? kRemoteRfuSliceCycles : kRemoteLinkSliceCycles;
                uint32_t step = stepCoreSlice(core, &sliceEvent0, sliceBudget);
                const uint32_t adv = step > 0 ? step : 1;
                ran += adv;
                pollCycleAccum += adv;
                frameSlices++;
                if (pollCycleAccum >= pollIntervalCycles) {
                    pollCycleAccum = 0;
                    const int64_t p0 = nowNanos();
                    remoteLink->poll();
                    const uint32_t pUs = static_cast<uint32_t>((nowNanos() - p0) / 1000LL);
                    diagPolls++;
                    diagPollTotalUs += pUs;
                    diagPollMaxUs = std::max(diagPollMaxUs, pUs);
                }
            }
            if (remoteLink->isRfuActive()) {
                const int64_t p0 = nowNanos();
                remoteLink->poll();
                const uint32_t pUs = static_cast<uint32_t>((nowNanos() - p0) / 1000LL);
                diagPolls++;
                diagPollTotalUs += pUs;
                diagPollMaxUs = std::max(diagPollMaxUs, pUs);
            }

            if (remoteLink->isRfuActive()) {
                const int64_t endNs = nowNanos();
                const uint32_t frameUs = static_cast<uint32_t>((endNs - frameStartNs) / 1000LL);
                diagFrames++;
                diagSlices += frameSlices;
                diagTotalUs += frameUs;
                diagMaxFrameUs = std::max(diagMaxFrameUs, frameUs);
                if (diagLastLogNs == 0) {
                    diagLastLogNs = endNs;
                } else if ((endNs - diagLastLogNs) >= 1000000000LL) {
                    const uint32_t avgUs = diagFrames > 0 ? static_cast<uint32_t>(diagTotalUs / diagFrames) : 0u;
                    const uint32_t avgPollUs = diagPolls > 0 ? static_cast<uint32_t>(diagPollTotalUs / diagPolls) : 0u;
                    __android_log_print(
                        ANDROID_LOG_INFO, "aGBA-LT",
                        "EMU-STAT f=%u emuFps=%u slices=%u polls=%u frameUs[avg=%u max=%u] pollUs[avg=%u max=%u] ff=%d",
                        gba->video.frameCounter, diagFrames, diagSlices, diagPolls,
                        avgUs, diagMaxFrameUs, avgPollUs, diagPollMaxUs,
                        fastForward.load() ? 1 : 0);
                    diagFrames = 0;
                    diagSlices = 0;
                    diagPolls = 0;
                    diagTotalUs = 0;
                    diagMaxFrameUs = 0;
                    diagPollTotalUs = 0;
                    diagPollMaxUs = 0;
                    diagLastLogNs = endNs;
                }
            }
        } else {
            core->runFrame(core);
        }
    } else {
        core->runFrame(core);
    }
    if (!rewindActive) {
        return;
    }
    if (rew) {
        if (!mCoreRewindRestore(&rewindContext, core, 1)) {
            rewindEmpty = true;
        }
        rewindContext.rewindFrameCounter = rewindInterval;
    } else {
        if (rewindContext.rewindFrameCounter == 0) {
            mCoreRewindAppend(&rewindContext, core);
            rewindContext.rewindFrameCounter = rewindInterval;
        }
        rewindContext.rewindFrameCounter--;
    }
}

void Emulator::publishFrame() {
    struct mCore* target = activeCore();
    if (!target) {
        return;
    }
    const auto& srcBuffer = (target == core2) ? videoBuffer2 : videoBuffer;
    unsigned width = 0;
    unsigned height = 0;
    target->currentVideoSize(target, &width, &height);
    if (width == 0 || height == 0 || width > kVideoStride || height > kVideoRows || srcBuffer.empty()) {
        return;
    }
    std::lock_guard<std::mutex> lock(frameMutex);
    uint32_t* out = reinterpret_cast<uint32_t*>(frontBuffer.data());
    for (unsigned y = 0; y < height; ++y) {
        const uint32_t* in = &srcBuffer[static_cast<size_t>(y) * kVideoStride];
        for (unsigned x = 0; x < width; ++x) {
            *out++ = in[x] | kOpaqueAlpha;
        }
    }
    frameWidth = width;
    frameHeight = height;
    ++frameId;
}

void Emulator::pushAudio(bool silent) {
    struct mCore* active = activeCore();
    if (!active) {
        return;
    }
    if (core2) {
        struct mCore* inactive = (active == core2) ? core : core2;
        if (inactive) {
            mAudioBufferClear(inactive->getAudioBuffer(inactive));
        }
    }
    struct mAudioBuffer* input = active->getAudioBuffer(active);
    if (!input) {
        return;
    }
    if (silent || !audio.isOpen()) {
        mAudioBufferClear(input);
        return;
    }
    mAudioResamplerSetSource(&resampler, input, active->audioSampleRate(active), true);
    mAudioResamplerProcess(&resampler);
    size_t available = mAudioBufferAvailable(&outputBuffer);
    if (available == 0) {
        return;
    }
    available = std::min(available, audioScratch.size() / 2);
    size_t frames = mAudioBufferRead(&outputBuffer, audioScratch.data(), available);
    int volume = intOption("mute", 0) ? 0 : std::min(100, std::max(0, intOption("volume", 100)));
    if (volume != 100) {
        for (size_t i = 0; i < frames * 2; ++i) {
            audioScratch[i] = static_cast<int16_t>(audioScratch[i] * volume / 100);
        }
    }
    audio.write(audioScratch.data(), frames);
}

void Emulator::pace(bool fastForwardActive, bool isRewinding) {
    int speed = intOption("fastForwardSpeed", 0);
    if (fastForwardActive && speed <= 0 && !isRewinding) {
        resyncClock = true;
        return;
    }
    double divisor = fastForwardActive && speed > 0 && !isRewinding ? speed : 1.0;

    double frameSeconds = 1.0 / 60.0;
    {
        std::lock_guard<std::mutex> lock(coreMutex);
        struct mCore* target = activeCore();
        if (target && target->frequency(target) > 0) {
            frameSeconds = static_cast<double>(target->frameCycles(target)) / target->frequency(target);
        }
    }

    int64_t period = static_cast<int64_t>(frameSeconds / divisor * 1e9);
    int64_t now = nowNanos();
    if (resyncClock || nextFrameNanos < now - 100000000LL) {
        nextFrameNanos = now;
        resyncClock = false;
    }
    nextFrameNanos += period;
    int64_t sleepFor = nextFrameNanos - now;
    while (sleepFor > 0) {
        int wakeFd = -1;
        {
            std::lock_guard<std::mutex> lock(coreMutex);
            if (remoteLink && !isRewinding && remoteLink->isRfuActive()) {
                int rawFd = remoteLink->wakeFd();
                if (rawFd >= 0) {
                    wakeFd = dup(rawFd);
                }
            }
        }
        if (wakeFd < 0 || sleepFor < 1500000LL) {
            if (wakeFd >= 0) {
                close(wakeFd);
            }
            std::this_thread::sleep_for(std::chrono::nanoseconds(sleepFor));
            break;
        }
        const int waitMs = static_cast<int>(std::max<int64_t>(1, sleepFor / 1000000LL));
        pollfd pfd{wakeFd, POLLIN, 0};
        const int pr = ::poll(&pfd, 1, waitMs);
        close(wakeFd);

        if (pr > 0) {
            const short revents = pfd.revents;
            const bool hasFatalErr = (revents & (POLLERR | POLLHUP | POLLNVAL)) != 0;
            const bool hasPollIn = (revents & POLLIN) != 0;

            if (hasFatalErr || !hasPollIn) {
                {
                    std::lock_guard<std::mutex> lock(coreMutex);
                    if (remoteLink) {
                        remoteLink->markWakePipeBroken();
                    }
                }
                const int64_t rem = nextFrameNanos - nowNanos();
                if (rem > 0) {
                    std::this_thread::sleep_for(std::chrono::nanoseconds(rem));
                }
                break;
            } else {
                std::lock_guard<std::mutex> lock(coreMutex);
                if (remoteLink && !isRewinding && remoteLink->isRfuActive()) {
                    remoteLink->poll();
                }
            }
        } else if (pr == 0) {
            const int64_t rem = nextFrameNanos - nowNanos();
            if (rem > 0) {
                std::this_thread::sleep_for(std::chrono::nanoseconds(rem));
            }
            break;
        } else {
            if (errno == EINTR) {
                sleepFor = nextFrameNanos - nowNanos();
                continue;
            }
            {
                std::lock_guard<std::mutex> lock(coreMutex);
                if (remoteLink) {
                    remoteLink->markWakePipeBroken();
                }
            }
            const int64_t rem = nextFrameNanos - nowNanos();
            if (rem > 0) {
                std::this_thread::sleep_for(std::chrono::nanoseconds(rem));
            }
            break;
        }
        sleepFor = nextFrameNanos - nowNanos();
    }
}
