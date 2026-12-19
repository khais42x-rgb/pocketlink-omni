#include "LinkTransport.h"

#include <android/log.h>

#include <algorithm>
#include <array>
#include <cerrno>
#include <chrono>
#include <cmath>
#include <cstring>
#include <ctime>
#include <random>
#include <string>
#include <vector>

#include <arpa/inet.h>
#include <fcntl.h>
#include <netdb.h>
#include <poll.h>
#include <sys/resource.h>
#include <sys/socket.h>
#include <unistd.h>

#include <mgba/internal/gba/gba.h>
#include <mgba/internal/gba/io.h>
#include <mgba/internal/gba/sio.h>

#define LT_LOG(fmt, ...) __android_log_print(ANDROID_LOG_INFO, "aGBA-LT", fmt, ##__VA_ARGS__)

namespace {
constexpr char kMagic[] = "PLG1";
constexpr size_t kRoomSize = 6;
constexpr size_t kPeerSize = 16;
constexpr size_t kDataHeader = 31;
constexpr size_t kRelayHeader = 33;
constexpr size_t kPingPayloadSize = 20;
constexpr size_t kPongPayloadSize = 40;

uint32_t readBe32(const uint8_t* data) {
    return (static_cast<uint32_t>(data[0]) << 24) |
           (static_cast<uint32_t>(data[1]) << 16) |
           (static_cast<uint32_t>(data[2]) << 8) |
           static_cast<uint32_t>(data[3]);
}

void writeBe32(uint8_t* data, uint32_t value) {
    data[0] = static_cast<uint8_t>(value >> 24);
    data[1] = static_cast<uint8_t>(value >> 16);
    data[2] = static_cast<uint8_t>(value >> 8);
    data[3] = static_cast<uint8_t>(value);
}

uint64_t readBe64(const uint8_t* data) {
    return (static_cast<uint64_t>(readBe32(data)) << 32) |
           static_cast<uint64_t>(readBe32(data + 4));
}

void writeBe64(uint8_t* data, uint64_t value) {
    writeBe32(data, static_cast<uint32_t>(value >> 32));
    writeBe32(data + 4, static_cast<uint32_t>(value & 0xFFFFFFFFu));
}

uint64_t nowMonoNs() {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
}

int64_t nowWallNs() {
    timespec ts{};
    clock_gettime(CLOCK_REALTIME, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1000000000LL + static_cast<int64_t>(ts.tv_nsec);
}

bool createNonBlockingPipe(int fds[2]) {
    if (pipe(fds) != 0) {
        fds[0] = -1;
        fds[1] = -1;
        return false;
    }
    for (int i = 0; i < 2; ++i) {
        const int flags = fcntl(fds[i], F_GETFL, 0);
        if (flags < 0 || fcntl(fds[i], F_SETFL, flags | O_NONBLOCK) < 0) {
            close(fds[0]);
            close(fds[1]);
            fds[0] = -1;
            fds[1] = -1;
            return false;
        }
        const int fdFlags = fcntl(fds[i], F_GETFD, 0);
        if (fdFlags >= 0) {
            (void)fcntl(fds[i], F_SETFD, fdFlags | FD_CLOEXEC);
        }
    }
    return true;
}

}  // namespace

LinkTransport::LinkTransport(std::string host, int port, std::string room)
    : host_(std::move(host)), room_(std::move(room)), port_(port) {
    driver_.init = init;
    driver_.deinit = deinit;
    driver_.reset = reset;
    driver_.setMode = setMode;
    driver_.handlesMode = handlesMode;
    driver_.connectedDevices = connectedDevices;
    driver_.deviceId = deviceId;
    driver_.writeSIOCNT = writeSIOCNT;
    driver_.writeRCNT = writeRCNT;
    driver_.start = start;
    driver_.finishMultiplayer = finishMultiplayer;
    driver_.finishNormal8 = finishNormal8;
    driver_.finishNormal32 = finishNormal32;

    static constexpr char hex[] = "0123456789ABCDEF";
    std::random_device random;
    peer_.resize(kPeerSize);
    for (char& c : peer_) c = hex[random() & 0xF];
}

LinkTransport::~LinkTransport() {
    stopNetThread();
    for (int i = 0; i < 2; ++i) {
        if (netStopPipe_[i] >= 0) {
            close(netStopPipe_[i]);
            netStopPipe_[i] = -1;
        }
        if (emuWakePipe_[i] >= 0) {
            close(emuWakePipe_[i]);
            emuWakePipe_[i] = -1;
        }
    }
    if (socket_ >= 0) {
        close(socket_);
        socket_ = -1;
    }
}

struct GBASIODriver* LinkTransport::driver() {
    return &driver_;
}

void LinkTransport::poll() {
    pollRoom(true);
}

void LinkTransport::setFastForward(bool enabled) {
    fastForward_.store(enabled, std::memory_order_relaxed);
}

LinkTransport& LinkTransport::from(struct GBASIODriver* driver) {
    return *reinterpret_cast<LinkTransport*>(driver);
}

bool LinkTransport::init(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    createNonBlockingPipe(transport.netStopPipe_);
    if (!createNonBlockingPipe(transport.emuWakePipe_)) {
        transport.wakePipeBroken_.store(true, std::memory_order_relaxed);
    }
    transport.connect();
    if (driver->p && driver->p->p) {
        transport.rfu_.attach(
            driver->p,
            &driver->p->p->timing,
            transport.slot_.load(std::memory_order_relaxed),
            [&transport](uint16_t destSlot, RfuAdapter::NetType type, uint32_t headerWord,
                         const uint8_t* payload, size_t payloadSize) {
                transport.sendRfuPacket(destSlot, type, headerWord, payload, payloadSize);
            },
            [&transport]() {
                transport.pollRoom(false);
            });
        transport.rfu_.setDiagnosticsCallbacks(
            [&transport](int destSlot) {
                transport.peerPingTargetSlot_.store(destSlot, std::memory_order_release);
            },
            [&transport](uint64_t& outMonoNs, int64_t& outSharedWallNs,
                         double& outWallOffsetMs, uint32_t& outLastPeerFrame) {
                transport.getSharedClockInfo(outMonoNs, outSharedWallNs, outWallOffsetMs, outLastPeerFrame);
            });
    }
    transport.startNetThread();
    return true;
}

void LinkTransport::deinit(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    if (transport.joined_.load(std::memory_order_relaxed) &&
        transport.players_.load(std::memory_order_relaxed) > 1) {
        transport.sendRfuPacket(RfuAdapter::kBroadcastDest, RfuAdapter::NetType::Disconnect, 0, nullptr, 0);
    }
    transport.sendLeave();
    transport.stopNetThread();
    transport.rfu_.detach();
    delete &transport;
}

void LinkTransport::reset(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    transport.rfu_.reset();
    transport.rfuActiveFlag_.store(false, std::memory_order_relaxed);
    transport.peerPingTargetSlot_.store(-1, std::memory_order_release);
    {
        std::lock_guard<std::mutex> lock(transport.txMutex_);
        transport.sequence_ = 0;
    }
    transport.consecutiveTimeouts_.store(0, std::memory_order_relaxed);
    transport.peerActive_.store(false, std::memory_order_relaxed);
    transport.peerNormalSlave_.store(false, std::memory_order_relaxed);
    transport.hasLastMasterSeq_ = false;
    transport.lastMasterSeq_ = 0;
}

void LinkTransport::setMode(struct GBASIODriver* driver, enum GBASIOMode mode) {
    LinkTransport& transport = from(driver);
    if (mode == GBA_SIO_MULTI) {
        transport.rfu_.deactivate();
        transport.rfuActiveFlag_.store(false, std::memory_order_relaxed);
        transport.peerPingTargetSlot_.store(-1, std::memory_order_release);
    }
    transport.pollRoom(false);
}

bool LinkTransport::handlesMode(struct GBASIODriver*, enum GBASIOMode mode) {
    return mode == GBA_SIO_MULTI || mode == GBA_SIO_NORMAL_8 || mode == GBA_SIO_NORMAL_32;
}

int LinkTransport::connectedDevices(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    transport.pollRoom(false);
    return transport.joined_.load(std::memory_order_relaxed)
        ? std::max(0, transport.players_.load(std::memory_order_relaxed) - 1)
        : 0;
}

int LinkTransport::deviceId(struct GBASIODriver* driver) {
    return from(driver).slot_.load(std::memory_order_relaxed);
}

uint16_t LinkTransport::writeSIOCNT(struct GBASIODriver* driver, uint16_t value) {
    LinkTransport& transport = from(driver);
    transport.pollRoom(false);
    struct GBASIO* sio = driver->p;
    if (!sio) return value;

    const int curSlot = transport.slot_.load(std::memory_order_relaxed);
    const bool hasPeer = transport.joined_.load(std::memory_order_relaxed) &&
                         transport.players_.load(std::memory_order_relaxed) > 1;
    switch (sio->mode) {
    case GBA_SIO_MULTI:
        value = GBASIOMultiplayerSetSlave(value, curSlot != 0 || !hasPeer);
        value = GBASIOMultiplayerSetId(value, curSlot);
        sio->rcnt = GBASIORegisterRCNTSetSi(sio->rcnt, curSlot != 0);
        return hasPeer ? GBASIOMultiplayerFillReady(value) : GBASIOMultiplayerClearReady(value);
    case GBA_SIO_NORMAL_8:
    case GBA_SIO_NORMAL_32: {
        if (sio->mode == GBA_SIO_NORMAL_32 && transport.rfu_.isActive()) {
            transport.rfuActiveFlag_.store(true, std::memory_order_relaxed);
            return transport.rfu_.onWriteSIOCNT(value);
        }
        if (!GBASIONormalIsSc(value)) {
            if (hasPeer) {
                uint32_t seq = 0;
                {
                    std::lock_guard<std::mutex> lock(transport.txMutex_);
                    seq = transport.sequence_;
                }
                transport.sendPacket(static_cast<uint8_t>(sio->mode), seq, nullptr, 0);
                return GBASIONormalClearSi(value);
            }
            return GBASIONormalFillSi(value);
        }
        return (hasPeer && transport.peerNormalSlave_.load(std::memory_order_relaxed))
            ? GBASIONormalClearSi(value)
            : GBASIONormalFillSi(value);
    }
    default:
        return value;
    }
}

uint16_t LinkTransport::writeRCNT(struct GBASIODriver* driver, uint16_t value) {
    LinkTransport& transport = from(driver);
    if (driver->p && driver->p->mode == GBA_SIO_GPIO) {
        const uint16_t res = transport.rfu_.onWriteRCNT(value);
        transport.rfuActiveFlag_.store(transport.rfu_.isActive(), std::memory_order_relaxed);
        return res;
    }
    return value;
}

bool LinkTransport::start(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    struct GBASIO* sio = driver->p;
    if (!sio) return false;
    if (sio->mode == GBA_SIO_MULTI) {
        return transport.slot_.load(std::memory_order_relaxed) == 0;
    }
    if (sio->mode == GBA_SIO_NORMAL_8 || sio->mode == GBA_SIO_NORMAL_32) {
        return GBASIONormalIsSc(sio->siocnt);
    }
    return true;
}

void LinkTransport::signalEmuWake() {
    if (emuWakePipe_[1] < 0 || wakePipeBroken_.load(std::memory_order_relaxed)) return;
    const uint8_t b = 1;
    while (true) {
        const ssize_t n = write(emuWakePipe_[1], &b, 1);
        if (n == 1) {
            break;
        }
        if (n < 0 && errno == EINTR) {
            continue;
        }
        if (n < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
            break;
        }
        LT_LOG("signalEmuWake write err=%d (%s), disabling wake pipe", errno, strerror(errno));
        wakePipeBroken_.store(true, std::memory_order_release);
        break;
    }
}

void LinkTransport::drainEmuWakePipe() {
    if (emuWakePipe_[0] < 0 || wakePipeBroken_.load(std::memory_order_relaxed)) return;
    std::array<uint8_t, 64> drain{};
    while (true) {
        const ssize_t n = read(emuWakePipe_[0], drain.data(), drain.size());
        if (n > 0) {
            continue;
        }
        if (n < 0 && errno == EINTR) {
            continue;
        }
        if (n < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
            break;
        }
        if (n == 0) {
            LT_LOG("drainEmuWakePipe EOF, disabling wake pipe");
            wakePipeBroken_.store(true, std::memory_order_release);
            break;
        }
        LT_LOG("drainEmuWakePipe err=%d (%s), disabling wake pipe", errno, strerror(errno));
        wakePipeBroken_.store(true, std::memory_order_release);
        break;
    }
}

void LinkTransport::startNetThread() {
    if (socket_ < 0 || !addressResolved_ || netThread_.joinable()) return;
    netStopRequested_.store(false, std::memory_order_release);
    netThread_ = std::thread(&LinkTransport::netThreadLoop, this);
}

void LinkTransport::stopNetThread() {
    netStopRequested_.store(true, std::memory_order_release);
    if (netStopPipe_[1] >= 0) {
        const uint8_t b = 1;
        (void)write(netStopPipe_[1], &b, 1);
    }
    if (netThread_.joinable()) {
        netThread_.join();
    }
}

void LinkTransport::netThreadLoop() {
    errno = 0;
    const int prioRes = setpriority(PRIO_PROCESS, 0, -10);
    const int prioErr = errno;
    const int actualNice = getpriority(PRIO_PROCESS, 0);
    LT_LOG("netThread started nice=%d setprio=%d err=%d (%s)",
           actualNice, prioRes, prioRes == 0 ? 0 : prioErr,
           prioRes == 0 ? "ok" : strerror(prioErr));

    std::array<uint8_t, 2048> buf{};
    while (!netStopRequested_.load(std::memory_order_acquire)) {
        const uint64_t nowNs = nowMonoNs();
        const bool wantFastJoin = !joined_.load(std::memory_order_relaxed) ||
                                  players_.load(std::memory_order_relaxed) <= 1 ||
                                  rfuActiveFlag_.load(std::memory_order_relaxed);
        const uint64_t joinIntervalNs = wantFastJoin ? 2000000000ULL : 10000000000ULL;

        uint64_t lastJoinNs = 0;
        {
            std::lock_guard<std::mutex> lock(txMutex_);
            lastJoinNs = lastJoinAttemptMonoNs_;
        }
        if (lastJoinNs == 0 || (nowNs - lastJoinNs) >= joinIntervalNs) {
            sendJoin();
            lastJoinNs = nowMonoNs();
        }
        const uint64_t joinWaitMs =
            ((lastJoinNs + joinIntervalNs) > nowNs)
                ? ((lastJoinNs + joinIntervalNs - nowNs) / 1000000ULL)
                : 1ULL;

        uint64_t pingWaitMs = 250ULL;
        const int pingTarget = peerPingTargetSlot_.load(std::memory_order_acquire);
        if (pingTarget >= 0) {
            constexpr uint64_t kPingIntervalNs = 1000000000ULL;
            if (lastPeerPingTxMonoNs_ == 0 || (nowNs - lastPeerPingTxMonoNs_) >= kPingIntervalNs) {
                sendPeerPing(static_cast<uint16_t>(pingTarget));
            }
            const uint64_t nextPingNs = lastPeerPingTxMonoNs_ + kPingIntervalNs;
            const uint64_t nowAfter = nowMonoNs();
            pingWaitMs = (nextPingNs > nowAfter) ? ((nextPingNs - nowAfter) / 1000000ULL) : 1ULL;
        }

        const int timeoutMs = static_cast<int>(std::clamp<uint64_t>(std::min(joinWaitMs, pingWaitMs), 1ULL, 250ULL));
        pollfd pfds[2]{
            {socket_, POLLIN, 0},
            {netStopPipe_[0], POLLIN, 0},
        };
        const nfds_t nfds = (netStopPipe_[0] >= 0) ? 2 : 1;
        const int pr = ::poll(pfds, nfds, timeoutMs);
        if (pr < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (nfds == 2 && (pfds[1].revents & (POLLIN | POLLERR | POLLHUP))) {
            std::array<uint8_t, 32> stopDrain{};
            while (read(netStopPipe_[0], stopDrain.data(), stopDrain.size()) > 0) {}
            break;
        }
        if (pfds[0].revents & POLLIN) {
            const uint64_t drainStartNs = nowMonoNs();
            while (!netStopRequested_.load(std::memory_order_acquire)) {
                const ssize_t size = recv(socket_, buf.data(), buf.size(), MSG_DONTWAIT);
                if (size < 0) {
                    if (errno == EINTR) continue;
                    break;
                }
                const uint64_t rxMonoNs = nowMonoNs();
                const int64_t rxWallNs = nowWallNs();
                processIncomingDatagram(buf.data(), size, rxMonoNs, rxWallNs, true);
            }
            const uint32_t recvUs = static_cast<uint32_t>((nowMonoNs() - drainStartNs) / 1000ULL);
            std::lock_guard<std::mutex> lock(diagMutex_);
            diag_.maxRecvUs = std::max(diag_.maxRecvUs, recvUs);
        }
    }
}

void LinkTransport::sendJoin() {
    if (socket_ < 0 || !addressResolved_ || room_.size() != kRoomSize) return;
    std::array<uint8_t, 27> join{};
    memcpy(join.data(), kMagic, 4);
    join[4] = 'J';
    memcpy(join.data() + 5, room_.data(), kRoomSize);
    memcpy(join.data() + 11, peer_.data(), kPeerSize);

    std::lock_guard<std::mutex> lock(txMutex_);
    const uint64_t sentNs = nowMonoNs();
    const ssize_t sent = sendto(socket_, join.data(), join.size(), 0,
                                reinterpret_cast<sockaddr*>(&serverAddress_), serverAddressLength_);
    lastJoinAttemptMonoNs_ = sentNs;
    if (sent >= 0) {
        lastJoinSentMonoNs_ = sentNs;
        joinAckPending_ = true;
        std::lock_guard<std::mutex> dlock(diagMutex_);
        diag_.joinSent++;
    }
}

void LinkTransport::sendLeave() {
    if (socket_ < 0 || !addressResolved_ || room_.size() != kRoomSize ||
        !joined_.load(std::memory_order_relaxed)) {
        return;
    }
    std::array<uint8_t, 27> leave{};
    memcpy(leave.data(), kMagic, 4);
    leave[4] = 'L';
    memcpy(leave.data() + 5, room_.data(), kRoomSize);
    memcpy(leave.data() + 11, peer_.data(), kPeerSize);
    std::lock_guard<std::mutex> lock(txMutex_);
    sendto(socket_, leave.data(), leave.size(), 0,
           reinterpret_cast<sockaddr*>(&serverAddress_), serverAddressLength_);
    joined_.store(false, std::memory_order_relaxed);
}

void LinkTransport::sendPeerPing(uint16_t destSlot) {
    const uint64_t nowNs = nowMonoNs();
    if (peerPingWaiting_) {
        std::lock_guard<std::mutex> dlock(diagMutex_);
        diag_.peerPingTimeoutCount++;
        diag_.lastPeerPingTimeoutSeq = peerPingSeq_;
        LT_LOG("PEER-PING timeout seq=%u loss=%u f=%u",
               peerPingSeq_, diag_.peerPingTimeoutCount,
               emuFrame_.load(std::memory_order_relaxed));
    }
    peerPingSeq_ = static_cast<uint16_t>((peerPingSeq_ % 65535u) + 1u);
    peerPingSentMonoNs_ = nowNs;
    peerPingSentWallNs_ = nowWallNs();
    lastPeerPingTxMonoNs_ = nowNs;
    peerPingWaiting_ = true;

    std::array<uint8_t, kPingPayloadSize> payload{};
    writeBe64(payload.data(), peerPingSentMonoNs_);
    writeBe64(payload.data() + 8, static_cast<uint64_t>(peerPingSentWallNs_));
    writeBe32(payload.data() + 16, emuFrame_.load(std::memory_order_relaxed));

    const uint32_t hdr =
        (static_cast<uint32_t>(peerPingSeq_) << 16) |
        static_cast<uint32_t>(slot_.load(std::memory_order_relaxed) & 0xFFFF);
    sendRfuPacket(destSlot, RfuAdapter::NetType::Ping, hdr, payload.data(), payload.size());
}

bool LinkTransport::sendPacket(uint8_t mode, uint32_t sequence, const uint8_t* payload, size_t size) {
    if (socket_ < 0 || !addressResolved_ || size > 1024) return false;
    std::array<uint8_t, kDataHeader + 1 + 1024> packet;
    memcpy(packet.data(), kMagic, 4);
    packet[4] = 'D';
    memcpy(packet.data() + 5, room_.data(), kRoomSize);
    memcpy(packet.data() + 11, peer_.data(), kPeerSize);
    writeBe32(packet.data() + 27, sequence);
    packet[kDataHeader] = mode;
    if (size && payload) memcpy(packet.data() + kDataHeader + 1, payload, size);
    const size_t totalSize = kDataHeader + 1 + size;

    bool isRfuTraceable = (payload != nullptr && size >= 16 && mode == GBA_SIO_NORMAL_32 && readBe32(payload) == RfuAdapter::kNetMagic);
    RfuAdapter::RfuTraceRecord recTrace{};
    if (isRfuTraceable) {
        const uint32_t ptype = readBe32(payload + 8);
        const uint32_t headerWord = readBe32(payload + 12);
        const auto netType = static_cast<RfuAdapter::NetType>(ptype);
        if (netType == RfuAdapter::NetType::ClientSend || netType == RfuAdapter::NetType::HostSend ||
            netType == RfuAdapter::NetType::ClientAck || netType == RfuAdapter::NetType::HostAck) {
            recTrace.frameNum = emuFrame_.load(std::memory_order_relaxed);
            recTrace.tpSeq = sequence;
            recTrace.rfuSeq = static_cast<uint16_t>((headerWord >> 18) & 0x3FFFu);
            recTrace.payloadLen = static_cast<uint16_t>(size - 16);
            recTrace.deviceRole = (slot_.load(std::memory_order_relaxed) == 0) ? 1 : 2;
            recTrace.packetType = static_cast<uint8_t>(netType);
            recTrace.clNum = static_cast<uint8_t>(slot_.load(std::memory_order_relaxed));
        } else {
            isRfuTraceable = false;
        }
    }

    std::lock_guard<std::mutex> lock(txMutex_);
    if (isRfuTraceable) {
        recTrace.timestampNs = nowMonoNs();
        recTrace.eventStage = 3; // STAGE 3: SENDTO PRE
        rfu_.traceRing_.push(recTrace);
    }
    const auto t0 = std::chrono::steady_clock::now();
    const ssize_t sent = sendto(socket_, packet.data(), totalSize, 0,
                                reinterpret_cast<sockaddr*>(&serverAddress_), serverAddressLength_);
    const uint64_t postNs = nowMonoNs();
    if (isRfuTraceable) {
        recTrace.timestampNs = postNs;
        recTrace.eventStage = 4; // STAGE 4: SENDTO POST
        rfu_.traceRing_.push(recTrace);
    }
    const uint32_t us = static_cast<uint32_t>(
        std::chrono::duration_cast<std::chrono::microseconds>(
            std::chrono::steady_clock::now() - t0).count());
    {
        std::lock_guard<std::mutex> dlock(diagMutex_);
        diag_.sendtoCalls++;
        diag_.maxSendtoUs = std::max(diag_.maxSendtoUs, us);
        if (sent < 0) {
            diag_.sendtoErrs++;
        }
    }
    if (sent < 0) {
        LT_LOG("sendto err=%d (%s) us=%u", errno, strerror(errno), us);
    } else if (us > 2000) {
        LT_LOG("sendto slow us=%u size=%zu", us, totalSize);
    }
    return sent >= 0;
}

void LinkTransport::sendRfuPacket(uint16_t destSlot, RfuAdapter::NetType type, uint32_t headerWord,
                                  const uint8_t* payload, size_t payloadSize) {
    if (socket_ < 0 || !addressResolved_ || payloadSize > 128) return;
    std::array<uint8_t, 16 + 128> packet;
    writeBe32(packet.data(), RfuAdapter::kNetMagic);
    writeBe32(packet.data() + 4, destSlot);
    writeBe32(packet.data() + 8, static_cast<uint32_t>(type));
    writeBe32(packet.data() + 12, headerWord);
    if (payloadSize > 0 && payload) {
        memcpy(packet.data() + 16, payload, payloadSize);
    }
    uint32_t seq = 0;
    {
        std::lock_guard<std::mutex> lock(txMutex_);
        seq = sequence_++;
    }
    uint32_t rfuSeqVal = 0;
    bool hasRfuSeq = false;
    if (type == RfuAdapter::NetType::HostSend) {
        rfuSeqVal = (headerWord >> 16) & 0xFFFFu;
        hasRfuSeq = true;
    } else if (type == RfuAdapter::NetType::ClientSend) {
        rfuSeqVal = (headerWord >> 18) & 0xFFu;
        hasRfuSeq = true;
    }
    if (hasRfuSeq) {
        LT_LOG("[TP-SEND] dest=%u type=%u rfuSeq=%u tpSeq=%u len=%zu isRtx=unknown",
               destSlot, static_cast<uint32_t>(type), rfuSeqVal, seq, payloadSize);
    } else {
        LT_LOG("[TP-SEND] dest=%u type=%u rfuSeq=unknown tpSeq=%u len=%zu isRtx=unknown",
               destSlot, static_cast<uint32_t>(type), seq, payloadSize);
    }
    sendPacket(GBA_SIO_NORMAL_32, seq, packet.data(), 16 + payloadSize);
}

void LinkTransport::getSharedClockInfo(uint64_t& outMonoNs, int64_t& outSharedWallNs,
                                         double& outWallOffsetMs, uint32_t& outLastPeerFrame) const {
    outMonoNs = nowMonoNs();
    const int64_t localWallNs = nowWallNs();
    {
        std::lock_guard<std::mutex> lock(clockMutex_);
        if (hasWallOffset_) {
            outSharedWallNs = localWallNs + wallOffsetNs_;
            outWallOffsetMs = static_cast<double>(wallOffsetNs_) / 1000000.0;
        } else {
            outSharedWallNs = localWallNs;
            outWallOffsetMs = 0.0;
        }
    }
    outLastPeerFrame = lastPeerFrame_.load(std::memory_order_relaxed);
}

void LinkTransport::processIncomingDatagram(const uint8_t* data, ssize_t size,
                                            uint64_t rxMonoNs, int64_t rxWallNs,
                                            bool allowDirectLegacy) {
    if (size < 29 || memcmp(data, kMagic, 4) != 0 ||
        memcmp(data + 5, room_.data(), kRoomSize) != 0) {
        return;
    }

    if (data[4] == 'A' && memcmp(data + 11, peer_.data(), kPeerSize) == 0) {
        uint64_t rttUs = 0;
        bool hadAckPending = false;
        {
            std::lock_guard<std::mutex> lock(txMutex_);
            if (joinAckPending_) {
                joinAckPending_ = false;
                hadAckPending = true;
                rttUs = (rxMonoNs >= lastJoinSentMonoNs_)
                    ? (rxMonoNs - lastJoinSentMonoNs_) / 1000ULL
                    : 0ULL;
            }
        }
        if (hadAckPending) {
            std::lock_guard<std::mutex> dlock(diagMutex_);
            diag_.joinAck++;
            diag_.relayRttLastUs = static_cast<uint32_t>(rttUs);
            diag_.relayRttMaxUs = std::max(diag_.relayRttMaxUs, static_cast<uint32_t>(rttUs));
            diag_.relayRttTotalUs += rttUs;
            diag_.relayRttSamples++;
            if (rfuActiveFlag_.load(std::memory_order_relaxed)) {
                LT_LOG("RELAY-PING slot=%d pl=%d rttMs=%.2f",
                       data[27], std::max<int>(1, data[28]),
                       static_cast<double>(rttUs) / 1000.0);
            }
        }
        if (data[27] < 4) {
            const int newSlot = data[27];
            const int newPlayers = std::max<int>(1, data[28]);
            const int prevSlot = slot_.exchange(newSlot, std::memory_order_relaxed);
            const int prevPlayers = players_.exchange(newPlayers, std::memory_order_relaxed);
            const bool wasJoined = joined_.exchange(true, std::memory_order_relaxed);
            if (!wasJoined || prevSlot != newSlot || prevPlayers != newPlayers) {
                LT_LOG("Join ACK slot=%d players=%d room=%s", newSlot, newPlayers, room_.c_str());
                signalEmuWake();
            }
        }
        return;
    }

    if (data[4] != 'D' || size < static_cast<ssize_t>(kRelayHeader + 1) ||
        memcmp(data + 11, peer_.data(), kPeerSize) == 0) {
        return;
    }

    const int remoteSlot = data[27];
    if (remoteSlot < 0 || remoteSlot >= 4) return;

    const int minPlayers = std::max<int>(data[28], remoteSlot + 1);
    int prevPlayers = players_.load(std::memory_order_relaxed);
    while (minPlayers > prevPlayers &&
           !players_.compare_exchange_weak(prevPlayers, minPlayers, std::memory_order_relaxed)) {}
    joined_.store(true, std::memory_order_relaxed);
    peerActive_.store(true, std::memory_order_relaxed);
    consecutiveTimeouts_.store(0, std::memory_order_relaxed);

    {
        std::lock_guard<std::mutex> dlock(diagMutex_);
        diag_.recvDgrams++;
    }

    const uint32_t remoteSeq = readBe32(data + 29);
    const uint8_t remoteMode = data[kRelayHeader];
    const uint8_t* remotePayload = data + kRelayHeader + 1;
    const size_t remoteSize = static_cast<size_t>(size) - (kRelayHeader + 1);

    if (remoteMode == GBA_SIO_NORMAL_32 && remoteSize >= 16 &&
        readBe32(remotePayload) == RfuAdapter::kNetMagic) {
        const uint32_t destSlot = readBe32(remotePayload + 4);
        const uint32_t ptype = readBe32(remotePayload + 8);
        const uint32_t headerWord = readBe32(remotePayload + 12);
        const int curSlot = slot_.load(std::memory_order_relaxed);
        if (destSlot != RfuAdapter::kBroadcastDest && static_cast<int>(destSlot) != curSlot) {
            return;
        }
        const auto netType = static_cast<RfuAdapter::NetType>(ptype);
        {
            std::lock_guard<std::mutex> dlock(diagMutex_);
            diag_.recvRfuDgrams++;
        }
        const uint8_t* rfuPayload = remotePayload + 16;
        const size_t rfuLen = remoteSize - 16;

        if (netType == RfuAdapter::NetType::Ping) {
            uint64_t t1Mono = 0;
            uint64_t t1Wall = 0;
            uint32_t peerFrame = 0;
            if (rfuLen >= kPingPayloadSize) {
                t1Mono = readBe64(rfuPayload);
                t1Wall = readBe64(rfuPayload + 8);
                peerFrame = readBe32(rfuPayload + 16);
                lastPeerFrame_.store(peerFrame, std::memory_order_relaxed);
            }
            const int64_t txWallNs = nowWallNs();
            const uint64_t nowAfterMono = nowMonoNs();
            const uint32_t peerEchoUs = static_cast<uint32_t>(
                (nowAfterMono >= rxMonoNs) ? ((nowAfterMono - rxMonoNs) / 1000ULL) : 0ULL);

            std::array<uint8_t, kPongPayloadSize> pongPayload{};
            writeBe64(pongPayload.data(), t1Mono);
            writeBe64(pongPayload.data() + 8, t1Wall);
            writeBe64(pongPayload.data() + 16, static_cast<uint64_t>(rxWallNs));
            writeBe64(pongPayload.data() + 24, static_cast<uint64_t>(txWallNs));
            writeBe32(pongPayload.data() + 32, peerEchoUs);
            writeBe32(pongPayload.data() + 36, emuFrame_.load(std::memory_order_relaxed));
            sendRfuPacket(static_cast<uint16_t>(remoteSlot), RfuAdapter::NetType::Pong,
                          headerWord, pongPayload.data(), pongPayload.size());
            return;
        }

        if (netType == RfuAdapter::NetType::Pong) {
            const uint16_t seq = static_cast<uint16_t>(headerWord >> 16);
            if (rfuLen >= kPongPayloadSize) {
                const int64_t t1Wall = static_cast<int64_t>(readBe64(rfuPayload + 8));
                const int64_t t2Wall = static_cast<int64_t>(readBe64(rfuPayload + 16));
                const int64_t t3Wall = static_cast<int64_t>(readBe64(rfuPayload + 24));
                const uint32_t peerEchoUs = readBe32(rfuPayload + 32);
                const uint32_t peerFrame = readBe32(rfuPayload + 36);
                lastPeerFrame_.store(peerFrame, std::memory_order_relaxed);

                bool matched = false;
                uint64_t netRttUs = 0;
                if (peerPingWaiting_ && seq == peerPingSeq_) {
                    peerPingWaiting_ = false;
                    matched = true;
                    netRttUs = (rxMonoNs >= peerPingSentMonoNs_)
                        ? (rxMonoNs - peerPingSentMonoNs_) / 1000ULL
                        : 0ULL;
                }
                if (matched) {
                    if (curSlot != 0 && remoteSlot == 0 && t1Wall != 0 && t2Wall != 0 && t3Wall != 0) {
                        const int64_t t4Wall = rxWallNs;
                        const int64_t offsetNs = ((t2Wall - t1Wall) + (t3Wall - t4Wall)) / 2;
                        std::lock_guard<std::mutex> clockLock(clockMutex_);
                        if (!hasWallOffset_ || netRttUs < bestPingRttUs_) {
                            bestPingRttUs_ = netRttUs;
                            wallOffsetNs_ = offsetNs;
                            hasWallOffset_ = true;
                        } else if (netRttUs <= bestPingRttUs_ + 15000ULL) {
                            wallOffsetNs_ = (wallOffsetNs_ * 3 + offsetNs) / 4;
                        }
                    }
                    QueuedRfuPacket qp{};
                    qp.senderSlot = static_cast<uint16_t>(remoteSlot);
                    qp.type = RfuAdapter::NetType::Pong;
                    qp.headerWord = headerWord;
                    qp.rxMonoNs = rxMonoNs;
                    qp.isPong = true;
                    qp.pongSeq = seq;
                    qp.pongNetRttUs = netRttUs;
                    qp.peerEchoUs = peerEchoUs;
                    qp.pongPeerFrame = peerFrame;
                    {
                        std::lock_guard<std::mutex> rlock(rxMutex_);
                        rfuRxQueue_.push_back(qp);
                    }
                    signalEmuWake();
                }
            }
            return;
        }

        QueuedRfuPacket qp{};
        qp.senderSlot = static_cast<uint16_t>(remoteSlot);
        qp.type = netType;
        qp.headerWord = headerWord;
        qp.payloadLen = std::min<size_t>(rfuLen, qp.payload.size());
        if (qp.payloadLen > 0) {
            memcpy(qp.payload.data(), rfuPayload, qp.payloadLen);
        }
        qp.rxMonoNs = rxMonoNs;
        qp.tpSeq = remoteSeq;
        {
            std::lock_guard<std::mutex> rlock(rxMutex_);
            rfuRxQueue_.push_back(qp);
        }

        const uint64_t qInsertMonoNs = nowMonoNs();
        if (netType == RfuAdapter::NetType::ClientSend || netType == RfuAdapter::NetType::HostSend ||
            netType == RfuAdapter::NetType::ClientAck || netType == RfuAdapter::NetType::HostAck) {
            RfuAdapter::RfuTraceRecord rec5{};
            rec5.timestampNs = rxMonoNs;
            rec5.frameNum = emuFrame_.load(std::memory_order_relaxed);
            rec5.tpSeq = remoteSeq;
            rec5.rfuSeq = static_cast<uint16_t>((headerWord >> 18) & 0x3FFFu);
            rec5.payloadLen = static_cast<uint16_t>(qp.payloadLen);
            rec5.deviceRole = (slot_.load(std::memory_order_relaxed) == 0) ? 1 : 2;
            rec5.packetType = static_cast<uint8_t>(netType);
            rec5.eventStage = 5; // STAGE 5: UDP RECV SOCKET
            rec5.clNum = static_cast<uint8_t>(remoteSlot);
            rfu_.traceRing_.push(rec5);

            RfuAdapter::RfuTraceRecord rec6{};
            rec6.timestampNs = qInsertMonoNs;
            rec6.frameNum = emuFrame_.load(std::memory_order_relaxed);
            rec6.tpSeq = remoteSeq;
            rec6.rfuSeq = static_cast<uint16_t>((headerWord >> 18) & 0x3FFFu);
            rec6.payloadLen = static_cast<uint16_t>(qp.payloadLen);
            rec6.deviceRole = (slot_.load(std::memory_order_relaxed) == 0) ? 1 : 2;
            rec6.packetType = static_cast<uint8_t>(netType);
            rec6.eventStage = 6; // STAGE 6: RFU RX Q INSERT
            rec6.clNum = static_cast<uint8_t>(remoteSlot);
            rfu_.traceRing_.push(rec6);
        }
        signalEmuWake();
        return;
    }

    if (remoteMode == GBA_SIO_MULTI) {
        peerNormalSlave_.store(false, std::memory_order_relaxed);
    } else if ((remoteMode == GBA_SIO_NORMAL_8 || remoteMode == GBA_SIO_NORMAL_32) && remoteSize == 0) {
        peerNormalSlave_.store(true, std::memory_order_relaxed);
    }

    if (!allowDirectLegacy) return;
    {
        std::lock_guard<std::mutex> llock(legacyMutex_);
        if (legacyRxQueue_.size() >= 64) {
            legacyRxQueue_.pop_front();
        }
        QueuedLegacyPacket lp{};
        lp.remoteSlot = remoteSlot;
        lp.sequence = remoteSeq;
        lp.mode = remoteMode;
        lp.payload.assign(remotePayload, remotePayload + remoteSize);
        legacyRxQueue_.push_back(std::move(lp));
    }
    legacyCv_.notify_all();
    signalEmuWake();
}

void LinkTransport::syncSioState() {
    struct GBASIO* sio = driver_.p;
    if (!sio || sio->mode != GBA_SIO_MULTI) return;
    const int curSlot = slot_.load(std::memory_order_relaxed);
    const bool hasPeer = joined_.load(std::memory_order_relaxed) &&
                         players_.load(std::memory_order_relaxed) > 1;
    sio->siocnt = GBASIOMultiplayerSetSlave(sio->siocnt, curSlot != 0 || !hasPeer);
    sio->siocnt = GBASIOMultiplayerSetId(sio->siocnt, curSlot);
    sio->siocnt = hasPeer ? GBASIOMultiplayerFillReady(sio->siocnt) : GBASIOMultiplayerClearReady(sio->siocnt);
    sio->rcnt = GBASIORegisterRCNTSetSi(sio->rcnt, curSlot != 0);
}

void LinkTransport::pollRoom(bool allowDispatch) {
    if (socket_ < 0 || !addressResolved_ || pollingRoom_) return;
    const auto now = std::chrono::steady_clock::now();
    {
        std::lock_guard<std::mutex> dlock(diagMutex_);
        if (allowDispatch) diag_.pollTrueCalls++;
        else diag_.pollFalseCalls++;
    }
    pollingRoom_ = true;

    drainEmuWakePipe();
    emuFrame_.store(rfu_.currentFrame(), std::memory_order_relaxed);
    rfu_.setSelfSlot(slot_.load(std::memory_order_relaxed));
    rfuActiveFlag_.store(rfu_.isActive(), std::memory_order_relaxed);

    {
        std::lock_guard<std::mutex> rlock(rxMutex_);
        if (!rfuRxQueue_.empty()) {
            rfuDispatchScratch_.swap(rfuRxQueue_);
        }
    }

    uint32_t timeoutCount = 0;
    uint16_t timeoutSeq = 0;
    bool reportTimeout = false;
    {
        std::lock_guard<std::mutex> dlock(diagMutex_);
        if (diag_.peerPingTimeoutCount > diag_.peerPingTimeoutReported) {
            diag_.peerPingTimeoutReported = diag_.peerPingTimeoutCount;
            timeoutCount = diag_.peerPingTimeoutCount;
            timeoutSeq = diag_.lastPeerPingTimeoutSeq;
            reportTimeout = true;
        }
    }
    if (reportTimeout) {
        rfu_.onPeerPingTimeout(timeoutSeq, timeoutCount);
    }

    bool triggerRfuPoll = false;
    const uint64_t dispatchMonoNs = nowMonoNs();
    for (const auto& pkt : rfuDispatchScratch_) {
        if (pkt.isPong) {
            rfu_.onPeerPong(pkt.senderSlot, pkt.pongSeq, pkt.pongNetRttUs,
                            pkt.peerEchoUs, pkt.rxMonoNs, pkt.pongPeerFrame);
            continue;
        }
        if (rfu_.isActive() && pkt.type != RfuAdapter::NetType::Broadcast && pkt.rxMonoNs > 0 &&
            dispatchMonoNs >= pkt.rxMonoNs) {
            const uint64_t qUs = (dispatchMonoNs - pkt.rxMonoNs) / 1000ULL;
            std::lock_guard<std::mutex> dlock(diagMutex_);
            diag_.qDelayTotalUs += qUs;
            diag_.qDelayMaxUs = std::max(diag_.qDelayMaxUs, static_cast<uint32_t>(qUs));
            diag_.qDelaySamples++;
        }
        if (pkt.type == RfuAdapter::NetType::ClientSend || pkt.type == RfuAdapter::NetType::HostSend ||
            pkt.type == RfuAdapter::NetType::ClientAck || pkt.type == RfuAdapter::NetType::HostAck) {
            RfuAdapter::RfuTraceRecord rec{};
            rec.timestampNs = dispatchMonoNs;
            rec.frameNum = emuFrame_.load(std::memory_order_relaxed);
            rec.tpSeq = pkt.tpSeq;
            rec.rfuSeq = static_cast<uint16_t>((pkt.headerWord >> 18) & 0x3FFFu);
            rec.payloadLen = static_cast<uint16_t>(pkt.payloadLen);
            rec.deviceRole = (slot_.load(std::memory_order_relaxed) == 0) ? 1 : 2;
            rec.packetType = static_cast<uint8_t>(pkt.type);
            rec.eventStage = 7; // STAGE 7: DISPATCH
            rec.clNum = static_cast<uint8_t>(pkt.senderSlot);
            rfu_.traceRing_.push(rec);
        }
        if (rfu_.onNetReceive(pkt.senderSlot, pkt.type, pkt.headerWord,
                              pkt.payload.data(), pkt.payloadLen, pkt.tpSeq)) {
            triggerRfuPoll = true;
        }
    }
    rfuDispatchScratch_.clear();

    if (rfu_.isActive()) {
        std::lock_guard<std::mutex> llock(legacyMutex_);
        legacyRxQueue_.clear();
    } else if (allowDispatch && driver_.p && driver_.p->p) {
        struct GBASIO* sio = driver_.p;
        struct GBA* gba = sio->p;
        const int curSlot = slot_.load(std::memory_order_relaxed);
        std::vector<QueuedLegacyPacket> legacyItems;
        {
            std::lock_guard<std::mutex> llock(legacyMutex_);
            if (!legacyRxQueue_.empty()) {
                legacyItems.assign(std::make_move_iterator(legacyRxQueue_.begin()),
                                   std::make_move_iterator(legacyRxQueue_.end()));
                legacyRxQueue_.clear();
            }
        }
        for (const auto& lp : legacyItems) {
            if (sio->mode == GBA_SIO_MULTI && curSlot > 0 && lp.remoteSlot == 0 &&
                lp.mode == GBA_SIO_MULTI && lp.payload.size() >= 2) {
                if (hasLastMasterSeq_ && lp.sequence == lastMasterSeq_) continue;
                lastMasterSeq_ = lp.sequence;
                hasLastMasterSeq_ = true;

                const uint16_t local = gba->memory.io[GBA_REG(SIOMLT_SEND)];
                const uint8_t reply[2] = {
                    static_cast<uint8_t>(local),
                    static_cast<uint8_t>(local >> 8),
                };
                sendPacket(GBA_SIO_MULTI, lp.sequence, reply, sizeof(reply));

                uint16_t data[4] = {0xFFFF, 0xFFFF, 0xFFFF, 0xFFFF};
                data[0] = static_cast<uint16_t>(lp.payload[0] | (lp.payload[1] << 8));
                if (curSlot < 4) data[curSlot] = local;
                mTimingDeschedule(&gba->timing, &sio->completeEvent);
                GBASIOMultiplayerFinishTransfer(sio, data, 0);
                break;
            }
            if ((sio->mode == GBA_SIO_NORMAL_8 || sio->mode == GBA_SIO_NORMAL_32) &&
                !GBASIONormalIsSc(sio->siocnt) && GBASIONormalIsStart(sio->siocnt) &&
                lp.mode == sio->mode && !lp.payload.empty()) {
                if (hasLastMasterSeq_ && lp.sequence == lastMasterSeq_) continue;
                if (sio->mode == GBA_SIO_NORMAL_8 && lp.payload.size() >= 1) {
                    lastMasterSeq_ = lp.sequence;
                    hasLastMasterSeq_ = true;
                    const uint8_t local = static_cast<uint8_t>(gba->memory.io[GBA_REG(SIODATA8)]);
                    sendPacket(GBA_SIO_NORMAL_8, lp.sequence, &local, 1);
                    mTimingDeschedule(&gba->timing, &sio->completeEvent);
                    GBASIONormal8FinishTransfer(sio, lp.payload[0], 0);
                    break;
                }
                if (sio->mode == GBA_SIO_NORMAL_32 && lp.payload.size() >= 4) {
                    lastMasterSeq_ = lp.sequence;
                    hasLastMasterSeq_ = true;
                    const uint32_t local =
                        static_cast<uint32_t>(gba->memory.io[GBA_REG(SIODATA32_LO)]) |
                        (static_cast<uint32_t>(gba->memory.io[GBA_REG(SIODATA32_HI)]) << 16);
                    const uint8_t reply[4] = {
                        static_cast<uint8_t>(local),
                        static_cast<uint8_t>(local >> 8),
                        static_cast<uint8_t>(local >> 16),
                        static_cast<uint8_t>(local >> 24),
                    };
                    sendPacket(GBA_SIO_NORMAL_32, lp.sequence, reply, sizeof(reply));
                    const uint32_t remoteWord =
                        static_cast<uint32_t>(lp.payload[0]) |
                        (static_cast<uint32_t>(lp.payload[1]) << 8) |
                        (static_cast<uint32_t>(lp.payload[2]) << 16) |
                        (static_cast<uint32_t>(lp.payload[3]) << 24);
                    mTimingDeschedule(&gba->timing, &sio->completeEvent);
                    GBASIONormal32FinishTransfer(sio, remoteWord, 0);
                    break;
                }
            }
        }
    }

    if (triggerRfuPoll) {
        {
            std::lock_guard<std::mutex> dlock(diagMutex_);
            diag_.pollNowCalls++;
        }
        rfu_.pollNow();
    }
    syncSioState();

    const auto endNow = std::chrono::steady_clock::now();
    const uint32_t pollUs = static_cast<uint32_t>(
        std::chrono::duration_cast<std::chrono::microseconds>(endNow - now).count());
    {
        std::lock_guard<std::mutex> dlock(diagMutex_);
        diag_.maxPollUs = std::max(diag_.maxPollUs, pollUs);
        if (pollUs > 2000) {
            LT_LOG("pollRoom slow us=%u trigger=%d", pollUs, triggerRfuPoll ? 1 : 0);
        }
        if (diag_.lastStatTime.time_since_epoch().count() == 0) {
            diag_.lastStatTime = endNow;
        } else if (rfu_.isActive() && (endNow - diag_.lastStatTime) >= std::chrono::seconds(1)) {
            const double relayAvgMs = diag_.relayRttSamples > 0
                ? (static_cast<double>(diag_.relayRttTotalUs) / diag_.relayRttSamples) / 1000.0
                : (static_cast<double>(diag_.relayRttLastUs) / 1000.0);
            const double relayMaxMs = static_cast<double>(diag_.relayRttMaxUs) / 1000.0;
            const double qDelayAvgUs = diag_.qDelaySamples > 0
                ? static_cast<double>(diag_.qDelayTotalUs) / diag_.qDelaySamples
                : 0.0;
            LT_LOG("LT-STAT slot=%d pl=%d poll[T=%u F=%u skip=%u now=%u maxUs=%u recvMaxUs=%u] rx[d=%u rfu=%u] tx[n=%u err=%u maxUs=%u] join[%u/%u] relayMs[avg=%.1f max=%.1f] qDelayUs[avg=%.0f max=%u]",
                   slot_.load(std::memory_order_relaxed), players_.load(std::memory_order_relaxed),
                   diag_.pollTrueCalls, diag_.pollFalseCalls, diag_.pollSkipped,
                   diag_.pollNowCalls, diag_.maxPollUs, diag_.maxRecvUs,
                   diag_.recvDgrams, diag_.recvRfuDgrams,
                   diag_.sendtoCalls, diag_.sendtoErrs, diag_.maxSendtoUs,
                   diag_.joinSent, diag_.joinAck, relayAvgMs, relayMaxMs,
                   qDelayAvgUs, diag_.qDelayMaxUs);
            diag_.pollTrueCalls = diag_.pollFalseCalls = diag_.pollSkipped = diag_.pollNowCalls = 0;
            diag_.recvDgrams = diag_.recvRfuDgrams = diag_.sendtoCalls = diag_.sendtoErrs = 0;
            diag_.maxPollUs = diag_.maxRecvUs = diag_.maxSendtoUs = 0;
            diag_.relayRttMaxUs = 0;
            diag_.relayRttTotalUs = 0;
            diag_.relayRttSamples = 0;
            diag_.qDelayTotalUs = 0;
            diag_.qDelayMaxUs = 0;
            diag_.qDelaySamples = 0;
            diag_.lastStatTime = endNow;
        }
    }
    pollingRoom_ = false;
}

bool LinkTransport::connect() {
    if (host_.empty() || port_ < 1 || port_ > 65535 || room_.size() != kRoomSize) return false;

    addrinfo hints{};
    hints.ai_family = AF_INET;
    hints.ai_socktype = SOCK_DGRAM;
    addrinfo* result = nullptr;
    const std::string service = std::to_string(port_);
    if (getaddrinfo(host_.c_str(), service.c_str(), &hints, &result) != 0 || !result) return false;

    socket_ = socket(result->ai_family, result->ai_socktype, result->ai_protocol);
    if (socket_ < 0 || result->ai_addrlen > sizeof(serverAddress_)) {
        if (socket_ >= 0) {
            close(socket_);
            socket_ = -1;
        }
        freeaddrinfo(result);
        return false;
    }
    const int flags = fcntl(socket_, F_GETFL, 0);
    if (flags >= 0) {
        fcntl(socket_, F_SETFL, flags | O_NONBLOCK);
    }
    memcpy(&serverAddress_, result->ai_addr, result->ai_addrlen);
    serverAddressLength_ = static_cast<socklen_t>(result->ai_addrlen);
    addressResolved_ = true;
    freeaddrinfo(result);

    sendJoin();

    pollfd event{socket_, POLLIN, 0};
    if (::poll(&event, 1, 400) <= 0) {
        LT_LOG("connect timeout host=%s port=%d room=%s", host_.c_str(), port_, room_.c_str());
        return false;
    }
    std::array<uint8_t, 2048> initBuf{};
    while (true) {
        const ssize_t size = recv(socket_, initBuf.data(), initBuf.size(), MSG_DONTWAIT);
        if (size < 0) {
            if (errno == EINTR) continue;
            break;
        }
        processIncomingDatagram(initBuf.data(), size, nowMonoNs(), nowWallNs(), false);
    }
    const bool isJoined = joined_.load(std::memory_order_relaxed);
    LT_LOG("connect done host=%s port=%d room=%s joined=%d slot=%d players=%d",
           host_.c_str(), port_, room_.c_str(), isJoined ? 1 : 0,
           slot_.load(std::memory_order_relaxed), players_.load(std::memory_order_relaxed));
    return isJoined;
}

bool LinkTransport::sendTransfer(
    uint8_t mode, const uint8_t* payload, size_t size,
    std::vector<std::pair<int, std::vector<uint8_t>>>& received) {
    pollRoom(false);
    const int curPlayers = players_.load(std::memory_order_relaxed);
    if (socket_ < 0 || !joined_.load(std::memory_order_relaxed) || curPlayers <= 1 || size > 1024) {
        return false;
    }

    uint32_t sequence = 0;
    {
        std::lock_guard<std::mutex> lock(txMutex_);
        sequence = sequence_++;
    }
    if (!sendPacket(mode, sequence, payload, size)) return false;

    const bool ff = fastForward_.load(std::memory_order_relaxed);
    const bool peerAct = peerActive_.load(std::memory_order_relaxed);
    const int waitBudgetMs = ff
        ? (peerAct ? 2 : 0)
        : (peerAct ? (mode == GBA_SIO_MULTI ? 60 : 20) : 3);

    auto collectFromQueue = [&]() {
        std::lock_guard<std::mutex> llock(legacyMutex_);
        auto it = legacyRxQueue_.begin();
        while (it != legacyRxQueue_.end()) {
            if (it->sequence == sequence && it->mode == mode && !it->payload.empty()) {
                const int remoteSlot = it->remoteSlot;
                const auto duplicate = std::find_if(received.begin(), received.end(),
                    [remoteSlot](const auto& item) { return item.first == remoteSlot; });
                if (duplicate == received.end()) {
                    received.emplace_back(remoteSlot, std::move(it->payload));
                }
                it = legacyRxQueue_.erase(it);
            } else {
                ++it;
            }
        }
    };

    if (waitBudgetMs <= 0) {
        collectFromQueue();
    } else {
        const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(waitBudgetMs);
        auto quietDeadline = deadline;
        while (true) {
            collectFromQueue();
            const int targetPeers = std::max(1, players_.load(std::memory_order_relaxed) - 1);
            if (!received.empty() && static_cast<int>(received.size()) >= targetPeers) break;
            const auto now = std::chrono::steady_clock::now();
            if (now >= deadline) break;
            if (!received.empty() && now >= quietDeadline) break;

            const auto target = received.empty() ? deadline : std::min(deadline, quietDeadline);
            const size_t prevCount = received.size();
            {
                std::unique_lock<std::mutex> llock(legacyMutex_);
                legacyCv_.wait_until(llock, target, [&]() {
                    for (const auto& lp : legacyRxQueue_) {
                        if (lp.sequence == sequence && lp.mode == mode && !lp.payload.empty()) {
                            return true;
                        }
                    }
                    return false;
                });
            }
            collectFromQueue();
            if (received.size() > prevCount) {
                if (static_cast<int>(received.size()) >= targetPeers) break;
                quietDeadline = std::min(
                    deadline,
                    std::chrono::steady_clock::now() + std::chrono::milliseconds(ff ? 1 : 6));
            } else if (!received.empty()) {
                break;
            }
        }
    }

    if (received.empty()) {
        int curTimeouts = consecutiveTimeouts_.load(std::memory_order_relaxed);
        if (curTimeouts < 10) {
            consecutiveTimeouts_.store(curTimeouts + 1, std::memory_order_relaxed);
        }
        peerActive_.store(false, std::memory_order_relaxed);
        return false;
    }
    consecutiveTimeouts_.store(0, std::memory_order_relaxed);
    return true;
}

void LinkTransport::finishMultiplayer(struct GBASIODriver* driver, uint16_t data[4]) {
    LinkTransport& transport = from(driver);
    struct GBA* gba = driver->p ? driver->p->p : nullptr;
    const uint16_t local = gba ? gba->memory.io[GBA_REG(SIOMLT_SEND)] : 0xFFFF;
    const int curSlot = transport.slot_.load(std::memory_order_relaxed);
    for (int i = 0; i < 4; ++i) data[i] = 0xFFFF;
    if (curSlot >= 0 && curSlot < 4) {
        data[curSlot] = local;
    }
    if (curSlot > 0) return;

    uint8_t payload[2] = {static_cast<uint8_t>(local), static_cast<uint8_t>(local >> 8)};
    std::vector<std::pair<int, std::vector<uint8_t>>> received;
    transport.sendTransfer(GBA_SIO_MULTI, payload, sizeof(payload), received);
    for (const auto& [slot, bytes] : received) {
        if (slot < 4 && bytes.size() >= 2) data[slot] = static_cast<uint16_t>(bytes[0] | (bytes[1] << 8));
    }
}

uint8_t LinkTransport::finishNormal8(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    if (!transport.peerNormalSlave_.load(std::memory_order_relaxed)) return 0xFF;
    struct GBA* gba = driver->p ? driver->p->p : nullptr;
    const uint8_t local = gba ? static_cast<uint8_t>(gba->memory.io[GBA_REG(SIODATA8)]) : 0xFF;
    std::vector<std::pair<int, std::vector<uint8_t>>> received;
    transport.sendTransfer(GBA_SIO_NORMAL_8, &local, 1, received);
    if (received.empty() || received.front().second.empty()) return 0xFF;
    return received.front().second[0];
}

uint32_t LinkTransport::finishNormal32(struct GBASIODriver* driver) {
    LinkTransport& transport = from(driver);
    struct GBA* gba = driver->p ? driver->p->p : nullptr;
    const uint32_t local = gba
        ? static_cast<uint32_t>(gba->memory.io[GBA_REG(SIODATA32_LO)]) |
          (static_cast<uint32_t>(gba->memory.io[GBA_REG(SIODATA32_HI)]) << 16)
        : 0xFFFFFFFFu;
    if (transport.rfu_.isActive() || (local & 0xFFFFu) == 0x494Eu) {
        const uint32_t res = transport.rfu_.onTransfer32(local);
        transport.rfuActiveFlag_.store(transport.rfu_.isActive(), std::memory_order_relaxed);
        return res;
    }
    if (!transport.peerNormalSlave_.load(std::memory_order_relaxed)) {
        return 0xFFFFFFFFu;
    }
    uint8_t payload[4] = {
        static_cast<uint8_t>(local),
        static_cast<uint8_t>(local >> 8),
        static_cast<uint8_t>(local >> 16),
        static_cast<uint8_t>(local >> 24),
    };
    std::vector<std::pair<int, std::vector<uint8_t>>> received;
    transport.sendTransfer(GBA_SIO_NORMAL_32, payload, sizeof(payload), received);
    if (received.empty() || received.front().second.size() < 4) return 0xFFFFFFFFu;
    const auto& bytes = received.front().second;
    return static_cast<uint32_t>(bytes[0]) |
           (static_cast<uint32_t>(bytes[1]) << 8) |
           (static_cast<uint32_t>(bytes[2]) << 16) |
           (static_cast<uint32_t>(bytes[3]) << 24);
}
