#include "RfuAdapter.h"

#include <android/log.h>

#include <algorithm>
#include <chrono>
#include <cstring>
#include <ctime>
#include <sys/time.h>
#include <sys/system_properties.h>

#include <mgba/internal/gba/gba.h>
#include <mgba/internal/gba/io.h>
#include <mgba/internal/gba/sio.h>

#define RFU_LOG(fmt, ...) __android_log_print(ANDROID_LOG_INFO, "aGBA-RFU", "[slot=%d] " fmt, selfSlot_, ##__VA_ARGS__)

namespace {

constexpr uint32_t kCyclesPerFrame = 280896u;
constexpr int32_t kWaitTickCycles = 8192;
constexpr int32_t kIdleTickCycles = 32768;
constexpr uint32_t kWaitEventHoldoffCycles = 2048u;
constexpr uint32_t kBurstDrainHoldoffCycles = kCyclesPerFrame / 4u;
constexpr uint32_t kDefaultRtoCycles = kCyclesPerFrame * 18u;
constexpr uint32_t kMinRtoCycles = kCyclesPerFrame * 16u;
constexpr uint32_t kMaxRtoCycles = kCyclesPerFrame * 45u;
constexpr uint8_t kBroadcastIntervalFrames = 8;
constexpr uint8_t kHostUniByteLen = 73u;
constexpr uint8_t kClientUniByteLen = 16u;

constexpr uint8_t kCmdInit1 = 0x10;
constexpr uint8_t kCmdLinkPwr = 0x11;
constexpr uint8_t kCmdSysVer = 0x12;
constexpr uint8_t kCmdSysStat = 0x13;
constexpr uint8_t kCmdSlotStat = 0x14;
constexpr uint8_t kCmdBcstData = 0x16;
constexpr uint8_t kCmdSysCfg = 0x17;
constexpr uint8_t kCmdHostStart = 0x19;
constexpr uint8_t kCmdHostAccept = 0x1A;
constexpr uint8_t kCmdHostStop = 0x1B;
constexpr uint8_t kCmdBcrdStart = 0x1C;
constexpr uint8_t kCmdBcrdFetch = 0x1D;
constexpr uint8_t kCmdBcrdStop = 0x1E;
constexpr uint8_t kCmdConnect = 0x1F;
constexpr uint8_t kCmdIsConnected = 0x20;
constexpr uint8_t kCmdConnCompl = 0x21;
constexpr uint8_t kCmdSendData = 0x24;
constexpr uint8_t kCmdSendDataWait = 0x25;
constexpr uint8_t kCmdRecvData = 0x26;
constexpr uint8_t kCmdWait = 0x27;
constexpr uint8_t kCmdDisconnect = 0x30;
constexpr uint8_t kCmdRtxWait = 0x37;
constexpr uint8_t kCmdInit2 = 0x3D;

constexpr uint8_t kRespTimeout = 0x27;
constexpr uint8_t kRespData = 0x28;
constexpr uint8_t kRespDisconnect = 0x29;

constexpr uint32_t kConnInProgress = 0x01000000u;
constexpr uint32_t kConnFailed = 0x02000000u;
constexpr uint32_t kConnCompFail = 0x01000000u;

uint32_t readBe32(const uint8_t* ptr) {
    return (static_cast<uint32_t>(ptr[0]) << 24) |
           (static_cast<uint32_t>(ptr[1]) << 16) |
           (static_cast<uint32_t>(ptr[2]) << 8) |
           static_cast<uint32_t>(ptr[3]);
}

void writeBe32(uint8_t* ptr, uint32_t value) {
    ptr[0] = static_cast<uint8_t>(value >> 24);
    ptr[1] = static_cast<uint8_t>(value >> 16);
    ptr[2] = static_cast<uint8_t>(value >> 8);
    ptr[3] = static_cast<uint8_t>(value);
}

uint32_t readLe32(const uint8_t* ptr) {
    return static_cast<uint32_t>(ptr[0]) |
           (static_cast<uint32_t>(ptr[1]) << 8) |
           (static_cast<uint32_t>(ptr[2]) << 16) |
           (static_cast<uint32_t>(ptr[3]) << 24);
}

uint32_t seqDiff(uint32_t seq, uint32_t lastSeq, uint32_t modulus) {
    return (seq >= lastSeq) ? (seq - lastSeq) : (modulus - lastSeq + seq);
}

bool isNewerSeq(uint32_t seq, uint32_t lastSeq, uint32_t modulus) {
    if (seq == 0) return false;
    if (lastSeq == 0) return true;
    const uint32_t diff = seqDiff(seq, lastSeq, modulus);
    return diff > 0 && diff <= (modulus / 2u);
}

uint64_t nowNs() {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
}

bool readBoolProp(const char* name, bool defaultVal) {
    char val[PROP_VALUE_MAX] = {};
    const int len = __system_property_get(name, val);
    if (len <= 0) return defaultVal;
    if (val[0] == '1' || val[0] == 't' || val[0] == 'T' || val[0] == 'y' || val[0] == 'Y') {
        return true;
    }
    if (val[0] == '0' || val[0] == 'f' || val[0] == 'F' || val[0] == 'n' || val[0] == 'N') {
        return false;
    }
    return defaultVal;
}

static inline bool isLobbyPacket(size_t len, uint32_t w0) {
    if (w0 == 0) return true;
    if (len == kHostUniByteLen && ((w0 & 0x0000FFFFu) == 0x0046u || (w0 & 0x0000FFFFu) == 0x0049u || (w0 & 0x0000FFFFu) == 0x0026u)) return true;
    if (len == kClientUniByteLen && (w0 & 0x0000FFFFu) == 0x100Eu) return true;
    return false;
}

static inline bool isReplayableUniIdlePacket(size_t len, uint32_t w0) {
    if (len == kClientUniByteLen && (w0 & 0x0000FFFFu) == 0x100Eu) {
        return (w0 >> 16) == 0x0000u;
    }
    if (len == kHostUniByteLen && (w0 & 0x0000FFFFu) == 0x0046u) {
        return (w0 >> 16) <= 0x0005u;
    }
    return false;
}

using PacketKind = RfuAdapter::PacketKind;

static inline bool isBcastPacket(PacketKind k) {
    return k == PacketKind::Lobby || k == PacketKind::RoomIdle || k == PacketKind::RoomMoving;
}

static inline bool isHostUniRoomPacket(size_t len, uint32_t w0, uint32_t w1) {
    if (RfuAdapter::classifyPacket(true, len, w0, w1) == PacketKind::Txn) return false;
    if (w0 == 0) return true;
    if ((len == 73 || len == 20 || len == 21 || len == 13 || len == 19 || len == 18 || len == 3) &&
        ((w0 & 0xFFFFu) == 0x0046u || (w0 & 0xFFFFu) == 0x0049u || (w0 & 0xFFFFu) == 0x0026u)) {
        return true;
    }
    const auto k = RfuAdapter::classifyPacket(true, len, w0, w1);
    return k == PacketKind::RoomIdle || k == PacketKind::RoomMoving;
}

static inline bool isClientUniRoomPacket(size_t len, uint32_t w0, uint32_t w1) {
    if (RfuAdapter::classifyPacket(false, len, w0, w1) == PacketKind::Txn) return false;
    if (w0 == 0) return true;
    if ((len == 16 || len == 2 || len == 3) && (w0 & 0xFFFFu) == 0x100Eu) {
        return true;
    }
    const auto k = RfuAdapter::classifyPacket(false, len, w0, w1);
    return k == PacketKind::RoomIdle || k == PacketKind::RoomMoving;
}

// Returns: 1 = newly delivered to rx queue, 0 = buffered OOO, 2 = duplicate/stale (send cumulative ACK), -1 = rx queue full
template <typename RxQueueT, typename SeqT>
int acceptOrderedPacket(RxQueueT& rx, SeqT& lastSeq, uint32_t modulus, uint16_t seq,
                        const uint8_t* payload, uint16_t len,
                        size_t maxCap, bool dropOldest, uint32_t& droppedOldestCount) {
    if (seq == 0 || lastSeq == 0) {
        if (!rx.pushBounded(seq, payload, len, maxCap, dropOldest, droppedOldestCount)) return -1;
        if (seq != 0) lastSeq = static_cast<SeqT>(seq);
        return 1;
    }

    const uint32_t expected = (static_cast<uint32_t>(lastSeq) % modulus) + 1u;
    if (seq == expected) {
        if (!rx.pushBounded(seq, payload, len, maxCap, dropOldest, droppedOldestCount)) return -1;
        lastSeq = static_cast<SeqT>(seq);
        while (dropOldest || rx.count < maxCap) {
            const uint32_t nextExp = (static_cast<uint32_t>(lastSeq) % modulus) + 1u;
            bool advanced = false;
            for (auto& o : rx.ooo) {
                if (o.valid && o.seq == nextExp) {
                    if (!rx.pushBounded(o.seq, o.data.data(), o.len, maxCap, dropOldest, droppedOldestCount)) {
                        return 1;
                    }
                    o.valid = false;
                    lastSeq = static_cast<SeqT>(nextExp);
                    advanced = true;
                    break;
                }
            }
            if (!advanced) break;
        }
        return 1;
    }

    if (!isNewerSeq(seq, lastSeq, modulus)) {
        return 2;
    }

    for (const auto& o : rx.ooo) {
        if (o.valid && o.seq == seq) {
            return 2;
        }
    }
    for (auto& o : rx.ooo) {
        if (!o.valid) {
            o.valid = true;
            o.seq = seq;
            o.len = len;
            if (len > 0 && payload) {
                memcpy(o.data.data(), payload, len);
            }
            return 0;
        }
    }

    // OOO staging overflow (> kMaxOooQueue gap): advance to lowest buffered seq so queue never wedges
    size_t bestIdx = 0;
    uint32_t bestDist = UINT32_MAX;
    for (size_t i = 0; i < rx.ooo.size(); ++i) {
        if (rx.ooo[i].valid) {
            const uint32_t d = seqDiff(rx.ooo[i].seq, lastSeq, modulus);
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
    }
    if (!rx.pushBounded(rx.ooo[bestIdx].seq, rx.ooo[bestIdx].data.data(), rx.ooo[bestIdx].len,
                        maxCap, dropOldest, droppedOldestCount)) {
        return -1;
    }
    lastSeq = static_cast<SeqT>(rx.ooo[bestIdx].seq);
    rx.ooo[bestIdx].valid = false;
    while (dropOldest || rx.count < maxCap) {
        const uint32_t nextExp = (static_cast<uint32_t>(lastSeq) % modulus) + 1u;
        bool advanced = false;
        for (auto& o : rx.ooo) {
            if (o.valid && o.seq == nextExp) {
                if (!rx.pushBounded(o.seq, o.data.data(), o.len, maxCap, dropOldest, droppedOldestCount)) {
                    break;
                }
                o.valid = false;
                lastSeq = static_cast<SeqT>(nextExp);
                advanced = true;
                break;
            }
        }
        if (!advanced) break;
    }
    const uint32_t nowExp = (static_cast<uint32_t>(lastSeq) % modulus) + 1u;
    if (seq == nowExp) {
        if (!rx.pushBounded(seq, payload, len, maxCap, dropOldest, droppedOldestCount)) return -1;
        lastSeq = static_cast<SeqT>(seq);
        return 1;
    }
    rx.ooo[bestIdx].valid = true;
    rx.ooo[bestIdx].seq = seq;
    rx.ooo[bestIdx].len = len;
    if (len > 0 && payload) {
        memcpy(rx.ooo[bestIdx].data.data(), payload, len);
    }
    return 0;
}

}  // namespace

RfuAdapter::PacketKind RfuAdapter::classifyPacket(bool fromHost, size_t len, uint32_t w0, uint32_t w1) {
    // 1. Transaction tag check: MSB tag 0x88 or 0x89 (Trade room / block transfers)
    uint8_t tag0 = static_cast<uint8_t>(w0 >> 24);
    uint8_t tag1 = static_cast<uint8_t>(w1 >> 24);
    if (tag0 == 0x88 || tag0 == 0x89 || tag1 == 0x88 || tag1 == 0x89) {
        return PacketKind::Txn;
    }

    // 2. Union Room interaction command detection: MUST be checked BEFORE len <= 4 guard!
    // Single-word (len == 4, w1 == 0) interaction/OK packets must be classified as Txn.
    uint16_t w0_hi = static_cast<uint16_t>(w0 >> 16);
    uint16_t w0_lo = static_cast<uint16_t>(w0 & 0xFFFF);
    uint16_t w1_hi = static_cast<uint16_t>(w1 >> 16);
    uint16_t w1_lo = static_cast<uint16_t>(w1 & 0xFFFF);

    auto isUrCmd = [](uint16_t val) {
        return val == 0x1111 || val == 0x2222 || val == 0x3333 || val == 0x4444 ||
               val == 0x5555 || val == 0x6666 || val == 0x7777 || val == 0x8888;
    };

    if (isUrCmd(w0_hi) || isUrCmd(w0_lo) || isUrCmd(w1_hi) || isUrCmd(w1_lo)) {
        return PacketKind::Txn;
    }

    // 3. Client interaction action detection (movement step > 5)
    if (!fromHost && w0_hi > 5) {
        return PacketKind::Txn;
    }

    // 4. Idle keepalive check: MUST be checked BEFORE w1 == 0 guard!
    if (w0 == 0) return PacketKind::RoomIdle;
    if (isLobbyPacket(len, w0)) {
        const bool hostIdle   = (w0 >> 24) == 0 && w1 == 0;
        const bool clientIdle = (w1 == 0);
        if (fromHost ? !hostIdle : !clientIdle) return PacketKind::Txn;
        return PacketKind::RoomIdle;
    }

    // 5. Lobby guard: Handshakes and Phase 1/2 lobby packets have len <= 4 or w1 == 0.
    if (len <= 4 || w1 == 0) {
        return PacketKind::Lobby;
    }

    // 5. Host room broadcast validation
    if (fromHost) {
        bool validHostLen = (len == 73 || len == 20 || len == 21 || len == 13 || len == 19 || len == 18);
        bool validHostHdr = (w0_lo == 0x0046 || w0_lo == 0x0049 || w0_lo == 0x0026);
        if (!validHostLen || !validHostHdr || w1_hi != 0) {
            return PacketKind::Txn;
        }
        return PacketKind::RoomIdle;
    }

    // 6. Client room broadcast validation
    bool validClientLen = (len == 16 || len == 7 || len == 6 || len == 5 || len == 4);
    if (!validClientLen) {
        return PacketKind::Txn;
    }

    if (w0_hi != 0) {
        return PacketKind::RoomMoving;
    }

    return PacketKind::RoomIdle;
}

RfuAdapter::~RfuAdapter() {
    detach();
}

void RfuAdapter::attach(struct GBASIO* sio, struct mTiming* timing, int selfSlot,
                        SendFn sendFn, PollFn pollFn) {
    detach();
    sio_ = sio;
    timing_ = timing;
    selfSlot_ = selfSlot;
    sendFn_ = std::move(sendFn);
    pollFn_ = std::move(pollFn);
    tickEvent_.context = this;
    tickEvent_.name = "GBA RFU Tick";
    tickEvent_.callback = onTickEvent;
    tickEvent_.priority = 0x82;
    loggedInitialFlags_ = false;
    reset();
    active_ = false;
    prevRcnt_ = sio ? sio->rcnt : 0x8000;
    prevSiocnt_ = sio ? sio->siocnt : 0;
}

void RfuAdapter::setDiagnosticsCallbacks(PingTargetFn pingTargetFn, SharedClockFn sharedClockFn) {
    pingTargetFn_ = std::move(pingTargetFn);
    sharedClockFn_ = std::move(sharedClockFn);
    lastNotifiedPingTarget_ = -1;
    updatePingTarget();
}

void RfuAdapter::detach() {
    if (timing_ && eventScheduled_) {
        mTimingDeschedule(timing_, &tickEvent_);
    }
    eventScheduled_ = false;
    sio_ = nullptr;
    timing_ = nullptr;
    sendFn_ = nullptr;
    pollFn_ = nullptr;
    pingTargetFn_ = nullptr;
    sharedClockFn_ = nullptr;
    active_ = false;
}

void RfuAdapter::deactivate() {
    if (timing_ && eventScheduled_) {
        mTimingDeschedule(timing_, &tickEvent_);
    }
    eventScheduled_ = false;
    active_ = false;
    comState_ = ComState::Reset;
    linkState_ = LinkState::Idle;
    host_ = HostState{};
    client_ = ClientState{};
    peerBcst_.fill(PeerBroadcast{});
    resetUniSteadyState("deactivate");
    updatePingTarget();
}

void RfuAdapter::reset() {
    if (timing_ && eventScheduled_) {
        mTimingDeschedule(timing_, &tickEvent_);
    }
    eventScheduled_ = false;
    frameCycleAccum_ = 0;
    prevData_ = 0;
    cnt_ = 0;
    cmd_ = 0;
    plen_ = 0;
    buf_.fill(0);
    timeoutFrames_ = 32;
    rtxMax_ = 4;
    timeoutCycles_ = 0;
    respTimeoutCycles_ = 0;
    waitEventHoldoffCycles_ = 0;
    lastHostAcceptLog_ = 0xFFFFFFFFu;
    lastRecvLog_ = 0xFFFFFFFFu;
    lastSendLog_ = 0xFFFFFFFFu;
    txBuf_.buf.fill(0);
    txBuf_.byteLen = 0;
    comState_ = ComState::Reset;
    linkState_ = LinkState::Idle;
    host_ = HostState{};
    client_ = ClientState{};
    peerBcst_.fill(PeerBroadcast{});
    diag_ = DiagStats{};
    hasNonUniFrame_ = false;
    lastNonUniFrame_ = 0;
    refreshRuntimeFlags(true);
    resetUniSteadyState("reset");
    lastPeerPongFrame_ = 0;
    cmd24BurstCount_ = 0;
    cmd24BurstStartFrame_ = 0;
    cmd25BurstCount_ = 0;
    cmd25BurstStartFrame_ = 0;
    loggedCmd24Keepalive_ = false;
    loggedCmd24Ni_ = false;
    loggedCmd25Ni_ = false;
    updatePingTarget();
    prevSiocnt_ = sio_ ? (sio_->siocnt & ~0x0004u) : 0;
    if (timing_) {
        lastTickTime_ = static_cast<uint32_t>(mTimingCurrentTime(timing_));
    }
}

uint32_t RfuAdapter::diagFrame() const {
    return (sio_ && sio_->p) ? sio_->p->video.frameCounter : 0u;
}

uint32_t RfuAdapter::diagCycles() const {
    return timing_ ? static_cast<uint32_t>(mTimingCurrentTime(timing_)) : 0u;
}

uint32_t RfuAdapter::hostPendingCount() const {
    uint32_t count = 0;
    for (const auto& e : host_.txQueue) {
        if (e.active && e.pendingSlots != 0) count++;
    }
    return count;
}

uint32_t RfuAdapter::clientPendingCount() const {
    uint32_t count = 0;
    for (const auto& e : client_.txQueue) {
        if (e.active) count++;
    }
    return count;
}

uint32_t RfuAdapter::currentRtoCycles(uint32_t srttUs, uint32_t rttvarUs) {
    if (srttUs == 0) return kDefaultRtoCycles;
    const uint32_t marginUs = std::max<uint32_t>(rttvarUs * 4u, 100000u);
    const uint32_t rtoUs = srttUs + marginUs;
    const uint64_t cycles = (static_cast<uint64_t>(rtoUs) * 16777ULL) / 1000ULL;
    return static_cast<uint32_t>(std::clamp<uint64_t>(cycles, kMinRtoCycles, kMaxRtoCycles));
}

void RfuAdapter::enqueueHostTx(uint16_t seq, uint8_t byteLen, uint8_t mask,
                               const std::array<uint32_t, 32>& words) {
    if (mask == 0) {
        RFU_LOG("[HOST-TX-BYPASS] role=Host seq=%u len=%u w0=%08X w1=%08X pk=%d isUni=0 reason=mask_zero count=0 cap=%zu send_status=not_sent_mask_zero tpSeq=unknown",
                seq, byteLen, byteLen >= 4 ? words[0] : 0u, byteLen >= 8 ? words[1] : 0u,
                static_cast<int>(classifyPacket(true, byteLen, byteLen >= 4 ? words[0] : 0u, byteLen >= 8 ? words[1] : 0u)),
                host_.txQueue.size());
        return;
    }
    uint32_t w0 = byteLen >= 4 ? words[0] : 0u;
    uint32_t w1 = byteLen >= 8 ? words[1] : 0u;
    const PacketKind pk = classifyPacket(true, byteLen, w0, w1);
    const bool isUni = isHostUniRoomPacket(byteLen, w0, w1);
    if (isUni) {
        size_t activeCount = 0;
        for (const auto& e : host_.txQueue) { if (e.active) activeCount++; }
        RFU_LOG("[HOST-TX-BYPASS] role=Host seq=%u len=%u w0=%08X w1=%08X pk=%d isUni=1 reason=isHostUniRoomPacket count=%zu cap=%zu send_status=send_attempted tpSeq=unknown",
                seq, byteLen, w0, w1, static_cast<int>(pk), activeCount, host_.txQueue.size());
        return;
    }

    size_t slot = 0;
    bool foundFree = false;
    uint64_t oldestNs = UINT64_MAX;
    for (size_t i = 0; i < host_.txQueue.size(); ++i) {
        if (!host_.txQueue[i].active) {
            slot = i;
            foundFree = true;
            break;
        }
        if (host_.txQueue[i].firstSentNs < oldestNs) {
            oldestNs = host_.txQueue[i].firstSentNs;
            slot = i;
        }
    }
    (void)foundFree;
    auto& entry = host_.txQueue[slot];
    entry.active = true;
    entry.seq = seq;
    entry.byteLen = byteLen;
    entry.pendingSlots = mask;
    entry.rtxCount = 0;
    entry.ageCycles = 0;
    entry.firstSentNs = nowNs();
    entry.words = words;
}

void RfuAdapter::enqueueClientTx(uint8_t seq, uint8_t byteLen, const std::array<uint32_t, 32>& words) {
    uint32_t w0 = byteLen >= 4 ? words[0] : 0u;
    uint32_t w1 = byteLen >= 8 ? words[1] : 0u;
    if (isClientUniRoomPacket(byteLen, w0, w1)) return;

    size_t slot = 0;
    uint64_t oldestNs = UINT64_MAX;
    for (size_t i = 0; i < client_.txQueue.size(); ++i) {
        if (!client_.txQueue[i].active) {
            slot = i;
            break;
        }
        if (client_.txQueue[i].firstSentNs < oldestNs) {
            oldestNs = client_.txQueue[i].firstSentNs;
            slot = i;
        }
    }
    auto& entry = client_.txQueue[slot];
    entry.active = true;
    entry.seq = seq;
    entry.byteLen = byteLen;
    entry.pendingSlots = 1;
    entry.rtxCount = 0;
    entry.ageCycles = 0;
    entry.firstSentNs = nowNs();
    entry.words = words;
}

void RfuAdapter::clearHostClientTxMask(uint32_t clNum) {
    const uint8_t clearBit = static_cast<uint8_t>(~(1u << clNum));
    for (auto& e : host_.txQueue) {
        if (e.active) {
            e.pendingSlots &= clearBit;
            if (e.pendingSlots == 0) {
                e.active = false;
            }
        }
    }
}

uint32_t RfuAdapter::diagQueueDepth() const {
    uint32_t count = 0;
    if (linkState_ == LinkState::Client) {
        count = static_cast<uint32_t>(client_.rx.count);
    } else if (linkState_ == LinkState::Host) {
        for (const auto& c : host_.clients) {
            if (c.devId) count += static_cast<uint32_t>(c.rx.count);
        }
    }
    return count;
}

bool RfuAdapter::diagShouldTrace(bool isSpike) {
    if (isSpike) return true;
    if (diag_.detailBudget > 0) {
        diag_.detailBudget--;
        return true;
    }
    return (++diag_.xchgCounter % 20u) == 0u;
}

void RfuAdapter::updatePingTarget() {
    int target = -1;
    if (linkState_ == LinkState::Client) {
        target = static_cast<int>(client_.hostSlot);
    } else if (linkState_ == LinkState::Host) {
        for (const auto& c : host_.clients) {
            if (c.devId) {
                target = static_cast<int>(c.peerSlot);
                break;
            }
        }
    }
    if (target != lastNotifiedPingTarget_) {
        lastNotifiedPingTarget_ = target;
        if (pingTargetFn_) {
            pingTargetFn_(target);
        }
    }
}

void RfuAdapter::logStateTrans(const char* event, uint32_t a, uint32_t b) {
    uint64_t monoNs = nowNs();
    int64_t sharedWallNs = 0;
    double offMs = 0.0;
    uint32_t peerF = lastPeerPongFrame_;
    if (sharedClockFn_) {
        sharedClockFn_(monoNs, sharedWallNs, offMs, peerF);
    } else {
        timespec ts{};
        clock_gettime(CLOCK_REALTIME, &ts);
        sharedWallNs = static_cast<int64_t>(ts.tv_sec) * 1000000000LL + static_cast<int64_t>(ts.tv_nsec);
    }
    if (sharedWallNs < 0) sharedWallNs = 0;
    const time_t sec = static_cast<time_t>(sharedWallNs / 1000000000LL);
    const int ms = static_cast<int>((sharedWallNs % 1000000000LL) / 1000000LL);
    struct tm tmNow{};
    localtime_r(&sec, &tmNow);
    RFU_LOG("STATE-TRANS %s shared=%02d:%02d:%02d.%03d offMs=%.1f monoMs=%llu f=%u peerF=%u link=%d com=%d uni=%d a=%u b=%u",
            event, tmNow.tm_hour, tmNow.tm_min, tmNow.tm_sec, ms,
            offMs, static_cast<unsigned long long>(monoNs / 1000000ULL),
            diagFrame(), peerF,
            static_cast<int>(linkState_), static_cast<int>(comState_),
            steadyUniActive_ ? 1 : 0, a, b);
}

void RfuAdapter::setLinkState(LinkState next, const char* reason) {
    if (linkState_ == next) return;
    const LinkState prev = linkState_;
    linkState_ = next;
    logStateTrans(reason ? reason : "linkChange",
                  static_cast<uint32_t>(prev),
                  static_cast<uint32_t>(next));
    updatePingTarget();
}

void RfuAdapter::refreshRuntimeFlags(bool force) {
    const uint64_t now = nowNs();
    if (!force && lastFlagRefreshNs_ != 0 && (now - lastFlagRefreshNs_) < 250000000ULL) {
        return;
    }
    lastFlagRefreshNs_ = now;
    const bool nextLocalWait = readBoolProp("debug.agba.local_wait", false);
    const bool nextLocalCmd27 = readBoolProp("debug.agba.local_cmd27", false);
    const bool nextUniReplay = readBoolProp("debug.agba.uni_replay", false);
    const bool nextUniSubframe = readBoolProp("debug.agba.uni_subframe", false);
    const bool changed = !loggedInitialFlags_ ||
                         nextLocalWait != flagLocalWait_ ||
                         nextLocalCmd27 != flagLocalCmd27_ ||
                         nextUniReplay != flagUniReplay_ ||
                         nextUniSubframe != flagUniSubframeHoldoff_;
    flagLocalWait_ = nextLocalWait;
    flagLocalCmd27_ = nextLocalCmd27;
    flagUniReplay_ = nextUniReplay;
    flagUniSubframeHoldoff_ = nextUniSubframe;
    if (changed) {
        loggedInitialFlags_ = true;
        RFU_LOG("RFU-FLAGS localWait=%d localCmd27=%d uniReplay=%d uniSubframe=%d",
                flagLocalWait_ ? 1 : 0,
                flagLocalCmd27_ ? 1 : 0,
                flagUniReplay_ ? 1 : 0,
                flagUniSubframeHoldoff_ ? 1 : 0);
    }
}

void RfuAdapter::markNonUniActivity() {
    hasNonUniFrame_ = true;
    lastNonUniFrame_ = diagFrame();
}

bool RfuAdapter::hasNonUniQuietWindow(uint32_t minQuietFrames) const {
    if (!hasNonUniFrame_) return true;
    const uint32_t curF = diagFrame();
    return curF >= lastNonUniFrame_ && (curF - lastNonUniFrame_) >= minQuietFrames;
}

bool RfuAdapter::clientWindowFull() const {
    if (clientPendingCount() >= kMaxClientOutstanding) return true;
    const uint8_t nextSeq = static_cast<uint8_t>((client_.txSeq % 255u) + 1u);
    return std::any_of(client_.txQueue.begin(), client_.txQueue.end(),
                       [nextSeq](const TxEntry& e) {
                           return e.active && seqDiff(nextSeq, e.seq, 255u) >= kMaxClientOutstanding;
                       });
}

int64_t RfuAdapter::getNowUs() const {
    struct timeval tv;
    gettimeofday(&tv, nullptr);
    return static_cast<int64_t>(tv.tv_sec) * 1000000LL + tv.tv_usec;
}

void RfuAdapter::enterLockstep(const char* reason) {
    if (rfuMode_ != RfuMode::Lockstep) {
        RFU_LOG("[RFU-MODE] -> Lockstep (reason: %s)", reason ? reason : "unspecified");
    }
    rfuMode_ = RfuMode::Lockstep;
    int64_t now = getNowUs();
    lockstepUntilUs_ = now + kLockHoldUs;
    bcastStreak_ = 0;
    idleStreak_ = 0;
    clearAllReplayStates();
}

void RfuAdapter::enterBroadcast(const char* reason) {
    if (rfuMode_ == RfuMode::Steady) {
        steadyReentryHoldUs_ = getNowUs() + kSteadyReentryUs;
    }
    if (rfuMode_ != RfuMode::Broadcast) {
        RFU_LOG("[RFU-MODE] -> Broadcast (reason: %s)", reason ? reason : "unspecified");
    }
    rfuMode_ = RfuMode::Broadcast;
    idleStreak_ = 0;
}

void RfuAdapter::enterSteady(const char* reason) {
    if (rfuMode_ != RfuMode::Steady) {
        RFU_LOG("[RFU-MODE] -> Steady (reason: %s)", reason ? reason : "unspecified");
    }
    rfuMode_ = RfuMode::Steady;
}
bool RfuAdapter::canLocalWait() const {
    if (rfuMode_ == RfuMode::Lockstep) {
        return false;
    }
    return flagLocalWait_;
}

bool RfuAdapter::canLocalCmd27() const {
    if (rfuMode_ == RfuMode::Lockstep) {
        return false;
    }
    return flagLocalCmd27_;
}

void RfuAdapter::updatePeerReplay(PeerReplayState& state, const uint8_t* data, size_t len, PacketKind kind) {
    if (kind != PacketKind::RoomIdle) {
        state.reset();
        sawNonIdleThisFrame_ = true;
        return;
    }

    if (state.lastRxLen == len && data && !state.lastRxData.empty() && memcmp(state.lastRxData.data(), data, len) == 0) {
        state.sameCount++;
        if (state.sameCount >= kStableSame) {
            state.rxStable = true;
        }
    } else {
        if (data && len > 0) {
            state.lastRxData.assign(data, data + len);
        } else {
            state.lastRxData.clear();
        }
        state.lastRxLen = len;
        state.sameCount = 1;
        state.rxStable = false;
        state.replayRun = 0;
    }
}

void RfuAdapter::clearAllReplayStates() {
    client_.replayState.reset();
    for (auto& c : host_.clients) {
        c.replayState.reset();
    }
}

bool RfuAdapter::canReplay(const PeerReplayState& state) const {
    if (rfuMode_ != RfuMode::Steady) {
        return false;
    }
    if (!flagUniReplay_) {
        return false;
    }
    return state.rxStable && (state.replayRun < kMaxReplayRun);
}

bool RfuAdapter::checkAllPeersStable() const {
    if (linkState_ == LinkState::Client) {
        return client_.replayState.rxStable;
    }
    if (linkState_ == LinkState::Host) {
        bool anyPeer = false;
        for (const auto& c : host_.clients) {
            if (c.devId) {
                anyPeer = true;
                if (!c.replayState.rxStable) return false;
            }
        }
        return anyPeer;
    }
    return false;
}

void RfuAdapter::tickUniFrame() {
    int64_t now = getNowUs();

    if (rfuMode_ == RfuMode::Lockstep) {
        if (now >= lockstepUntilUs_ && bcastStreak_ >= kBcastToExit) {
            enterBroadcast("Lockstep hold expired and broadcast streak restored");
        }
    } else if (rfuMode_ == RfuMode::Broadcast) {
        if (!sawNonIdleThisFrame_ && selfIdleThisFrame_ && checkAllPeersStable() && now >= steadyReentryHoldUs_) {
            idleStreak_++;
            if (idleStreak_ >= kSteadyEnter) {
                enterSteady("12 consecutive stable idle frames reached");
            }
        } else {
            idleStreak_ = 0;
        }
    } else if (rfuMode_ == RfuMode::Steady) {
        if (sawNonIdleThisFrame_ || !selfIdleThisFrame_ || !checkAllPeersStable()) {
            enterBroadcast("Non-idle activity detected");
        }
    }

    // Reset per-frame activity flags
    selfIdleThisFrame_ = false;
    sawNonIdleThisFrame_ = false;
}

void RfuAdapter::resetUniSteadyState(const char* reason, uint32_t nonIdleW0) {
    const bool wasActive = steadyUniActive_;
    steadyUniActive_ = false;
    steadyUniSent_ = false;
    steadyUniRecv_ = false;
    steadyUniStreak_ = 0;

    if (nonIdleW0 != 0) {
        enterLockstep(reason ? reason : "resetUni");
    } else {
        enterBroadcast(reason ? reason : "resetUni");
    }

    waitCompletedLocally_ = false;
    lastWaitCmd_ = 0;
    lastUniFrame_ = 0xFFFFFFFFu;
    clientJitterHoldFrames_ = 0;
    client_.hasLastValidUniRx = false;
    client_.lastRxWasUni = false;
    client_.lastValidUniLen = 0;
    clearAllReplayStates();
    for (auto& c : host_.clients) {
        c.hasLastValidUniRx = false;
        c.lastRxWasUni = false;
        c.lastValidUniLen = 0;
    }
    if (wasActive && reason && linkState_ != LinkState::Idle) {
        logStateTrans("uniReset", static_cast<uint32_t>(linkState_),
                      static_cast<uint32_t>(diagQueueDepth()));
    }
}

void RfuAdapter::onIdlePacketSeen() {
    if (negotiationLockout_ > 0) {
        steadyUniStreak_ = 0;
        return;
    }
    steadyUniStreak_++;
    if (!steadyUniActive_ && steadyUniStreak_ >= STEADY_UNI_ENTER_THRESHOLD) {
        steadyUniSent_ = true;
        steadyUniRecv_ = true;
        steadyUniActive_ = true;
        lastUniFrame_ = diagFrame();
        if (flagUniReplay_ && linkState_ == LinkState::Client && client_.rx.count < 2) {
            clientJitterHoldFrames_ = 2;
        }
        RFU_LOG("[RFU] Steady UNI Engaged (streak >= %u)", STEADY_UNI_ENTER_THRESHOLD);
        logStateTrans("uniEnter",
                      static_cast<uint32_t>(linkState_),
                      static_cast<uint32_t>(diagQueueDepth()));
    }
}

void RfuAdapter::updateSteadyUniState() {
    if (steadyUniActive_) return;
    onIdlePacketSeen();
}

void RfuAdapter::onPeerPong(uint16_t senderSlot, uint16_t seq, uint64_t netRttUs,
                            uint32_t peerEchoUs, uint64_t netRxMonoNs, uint32_t peerFrame) {
    const uint64_t now = nowNs();
    const uint64_t emuQUs = (now >= netRxMonoNs) ? (now - netRxMonoNs) / 1000ULL : 0ULL;
    const uint64_t appRttUs = netRttUs + emuQUs;
    lastPeerPongFrame_ = peerFrame;
    diag_.peerPingTotalUs += netRttUs;
    diag_.peerPingMaxUs = std::max(diag_.peerPingMaxUs, netRttUs);
    diag_.peerPingSamples++;
    if (diag_.detailBudget > 0 || netRttUs > 200000ULL || emuQUs > 10000ULL || (seq % 5u) == 0u) {
        RFU_LOG("PEER-PING from=%u seq=%u netRttMs=%.2f peerEchoUs=%u emuQMs=%.2f appRttMs=%.2f f=%u peerF=%u",
                senderSlot, seq,
                static_cast<double>(netRttUs) / 1000.0,
                peerEchoUs,
                static_cast<double>(emuQUs) / 1000.0,
                static_cast<double>(appRttUs) / 1000.0,
                diagFrame(), peerFrame);
    }
}

void RfuAdapter::onPeerPingTimeout(uint16_t seq, uint32_t totalLoss) {
    diag_.peerPingLoss = totalLoss;
    RFU_LOG("PEER-PING timeout seq=%u loss=%u f=%u", seq, totalLoss, diagFrame());
}

void RfuAdapter::diagMaybeLogSummary() {
    if (linkState_ == LinkState::Idle) return;
    const uint64_t now = nowNs();
    if (diag_.lastSummaryNs == 0) {
        diag_.lastSummaryNs = now;
        return;
    }
    if ((now - diag_.lastSummaryNs) < 1000000000ULL) return;
    const double avgWaitMs = diag_.waitSamples > 0
        ? (static_cast<double>(diag_.waitTotalUs) / diag_.waitSamples) / 1000.0
        : 0.0;
    const double maxWaitMs = static_cast<double>(diag_.waitMaxUs) / 1000.0;
    const double avgAckMs = diag_.ackSamples > 0
        ? (static_cast<double>(diag_.ackTotalUs) / diag_.ackSamples) / 1000.0
        : 0.0;
    const double maxAckMs = static_cast<double>(diag_.ackMaxUs) / 1000.0;
    const double avgPingMs = diag_.peerPingSamples > 0
        ? (static_cast<double>(diag_.peerPingTotalUs) / diag_.peerPingSamples) / 1000.0
        : 0.0;
    const double maxPingMs = static_cast<double>(diag_.peerPingMaxUs) / 1000.0;
    const uint32_t txSeq = (linkState_ == LinkState::Host) ? host_.txSeq : client_.txSeq;
    const uint32_t txPend = (linkState_ == LinkState::Host) ? hostPendingCount() : clientPendingCount();
    const uint32_t peerSeq = (linkState_ == LinkState::Host) ? host_.clients[0].lastClientSeq : client_.lastHostSeq;
    const uint32_t srttUs = (linkState_ == LinkState::Host) ? host_.srttUs : client_.srttUs;
    const uint32_t rttvarUs = (linkState_ == LinkState::Host) ? host_.rttvarUs : client_.rttvarUs;
    const double rttMs = static_cast<double>(srttUs) / 1000.0;
    const double rtoMs = (static_cast<double>(currentRtoCycles(srttUs, rttvarUs)) * 1000.0) / 16777216.0;
    RFU_LOG("RFU-STAT f=%u link=%d com=%d cmd[24=%u 25=%u 26=%u 27=%u 37=%u] wr=%u rtx=%u rxD=%u rxA=%u dup=%u ooo=%u q=%u maxQ=%u drop=%u txSeq=%u txPend=%u peerSeq=%u waitMs[avg=%.1f max=%.1f] ackMs[avg=%.1f max=%.1f] pingMs[avg=%.1f max=%.1f loss=%u] srtt=%.0f rto=%.0f uni=%d loc=%u rep=%u uniCoalesced=%u",
            diagFrame(), static_cast<int>(linkState_), static_cast<int>(comState_),
            diag_.cmd24, diag_.cmd25, diag_.cmd26, diag_.cmd27, diag_.cmd37,
            diag_.waitResp, diag_.rtxCount, diag_.rxData, diag_.rxAck,
            diag_.rxDup, diag_.rxOoo,
            diagQueueDepth(), diag_.maxQ, diag_.qDrops, txSeq, txPend, peerSeq,
            avgWaitMs, maxWaitMs, avgAckMs, maxAckMs, avgPingMs, maxPingMs, diag_.peerPingLoss,
            rttMs, rtoMs, steadyUniActive_ ? 1 : 0, diag_.waitLocal, diag_.uniReplay,
            diag_.uniCoalesced);
    diag_.cmd24 = diag_.cmd25 = diag_.cmd26 = diag_.cmd27 = diag_.cmd37 = 0;
    diag_.waitResp = diag_.rtxCount = diag_.rxData = diag_.rxAck = 0;
    diag_.waitLocal = diag_.uniReplay = diag_.uniCoalesced = 0;
    diag_.rxDup = diag_.rxOoo = 0;
    diag_.maxQ = diagQueueDepth();
    diag_.waitTotalUs = diag_.waitMaxUs = 0;
    diag_.waitSamples = 0;
    diag_.ackTotalUs = diag_.ackMaxUs = 0;
    diag_.ackSamples = 0;
    diag_.peerPingTotalUs = diag_.peerPingMaxUs = 0;
    diag_.peerPingSamples = 0;
    diag_.lastSummaryNs = now;
}

void RfuAdapter::onTickEvent(struct mTiming* timing, void* context, uint32_t) {
    auto* self = static_cast<RfuAdapter*>(context);
    if (!self) return;
    self->eventScheduled_ = false;
    const uint32_t now = static_cast<uint32_t>(mTimingCurrentTime(timing));
    uint32_t elapsed = now - self->lastTickTime_;
    self->lastTickTime_ = now;
    if (elapsed > kCyclesPerFrame * 2) {
        elapsed = kCyclesPerFrame;
    }
    self->tick(elapsed);
}

void RfuAdapter::scheduleTick(int32_t cycles) {
    if (!timing_ || !active_) return;
    if (eventScheduled_) {
        mTimingDeschedule(timing_, &tickEvent_);
        eventScheduled_ = false;
    } else {
        lastTickTime_ = static_cast<uint32_t>(mTimingCurrentTime(timing_));
    }
    mTimingSchedule(timing_, &tickEvent_, std::max<int32_t>(16, cycles));
    eventScheduled_ = true;
}

void RfuAdapter::tick(uint32_t cycles) {
    if (!sio_ || !active_) return;
    refreshRuntimeFlags(false);
    if (comState_ != ComState::Reset) {
        frameCycleAccum_ += cycles;
        while (frameCycleAccum_ >= kCyclesPerFrame) {
            frameCycleAccum_ -= kCyclesPerFrame;
            frameUpdate();
        }
    }
    processWaitState(cycles);
    processRetransmits(cycles);
    diagMaybeLogSummary();
    if (active_ && comState_ != ComState::Reset) {
        const bool waiting = (comState_ == ComState::WaitEvent || comState_ == ComState::WaitResp);
        scheduleTick(waiting ? kWaitTickCycles : kIdleTickCycles);
    }
}

uint16_t RfuAdapter::onWriteRCNT(uint16_t value) {
    if (sio_ && sio_->mode == GBA_SIO_GPIO) {
        if ((value & 0x0022u) == 0x0022u && (prevRcnt_ & 0x0022u) != 0x0022u) {
            RFU_LOG("RCNT reset trigger prev=%04X val=%04X com=%d link=%d siocnt=%04X cnt=%u/%u",
                    prevRcnt_, value, static_cast<int>(comState_), static_cast<int>(linkState_),
                    sio_->siocnt, cnt_, plen_);
            reset();
            active_ = true;
            scheduleTick(kIdleTickCycles);
        }
    }
    prevRcnt_ = value;
    return value & ~0x0004u;
}

uint16_t RfuAdapter::onWriteSIOCNT(uint16_t value) {
    if (sio_ && sio_->mode != GBA_SIO_NORMAL_32) {
        prevSiocnt_ = value;
        return value;
    }
    uint16_t newval = static_cast<uint16_t>((value & 0x7F8Bu) | (prevSiocnt_ & 0x0004u));
    if (newval & 0x0001u) {
        if ((newval & 0x0008u) && !(prevSiocnt_ & 0x0008u)) {
            newval &= ~0x0004u;
        }
    } else {
        if ((newval & 0x0008u) && !(prevSiocnt_ & 0x0008u)) {
            newval |= 0x0004u;
        }
        if (!(newval & 0x0008u) && (prevSiocnt_ & 0x0008u)) {
            newval &= ~0x0004u;
        }
        if ((newval & 0x008Cu) == 0x0080u) {
            if (comState_ == ComState::WaitResp) {
                scheduleTick(16);
            } else if (comState_ == ComState::WaitEvent) {
                scheduleTick(waitEventHoldoffCycles_ > 0
                                 ? static_cast<int32_t>(waitEventHoldoffCycles_)
                                 : 16);
            }
        }
    }
    prevSiocnt_ = newval;
    return newval;
}

uint16_t RfuAdapter::nextDevId() {
    uint16_t id = 0;
    while (id == 0) {
        const uint32_t ticks = timing_ ? static_cast<uint32_t>(mTimingCurrentTime(timing_)) : 0u;
        id = static_cast<uint16_t>(
            ((devIdSeq_++ * 0x405u) ^ ticks ^ (static_cast<uint32_t>(selfSlot_ + 1) * 0x2D93u)) & 0xFFFFu);
    }
    return id;
}

void RfuAdapter::sendBroadcast() {
    if (!sendFn_) return;
    std::array<uint8_t, 24> payload{};
    for (size_t i = 0; i < 6; ++i) {
        writeBe32(&payload[i * 4], host_.bdata[i]);
    }
    sendFn_(kBroadcastDest, NetType::Broadcast, host_.devId, payload.data(), payload.size());
}

void RfuAdapter::sendDataPayload(uint16_t destSlot, NetType type, uint32_t headerWord,
                                 const uint32_t* words, size_t byteLen) {
    if (!sendFn_) return;
    const size_t clamped = std::min<size_t>(byteLen, 128);
    std::array<uint8_t, 128> bytes{};
    for (size_t i = 0; i < clamped; ++i) {
        bytes[i] = static_cast<uint8_t>((words[i / 4] >> (8 * (i & 3))) & 0xFFu);
    }
    sendFn_(destSlot, type, headerWord, bytes.data(), clamped);
}

int32_t RfuAdapter::processCommand() {
    switch (cmd_) {
    case kCmdInit1:      // 0x10
    case kCmdBcstData:   // 0x16
    case kCmdSysCfg:     // 0x17
    case kCmdHostStart:  // 0x19
    case kCmdHostAccept: // 0x1A
    case kCmdHostStop:   // 0x1B
    case kCmdConnect:    // 0x1F
    case kCmdConnCompl:  // 0x21
    case kCmdDisconnect: // 0x30
    case kCmdInit2:      // 0x3D
        markNonUniActivity();
        if (steadyUniSent_ || steadyUniRecv_ || steadyUniActive_) {
            resetUniSteadyState("state_cmd");
        }
        break;
    default:
        break;
    }
    uint32_t cnt = 0;
    switch (cmd_) {
    case kCmdInit1:
    case kCmdInit2:
        return 0;

    case kCmdSysCfg:
        timeoutFrames_ = static_cast<uint8_t>(buf_[0] & 0xFFu);
        rtxMax_ = static_cast<uint8_t>((buf_[0] >> 8) & 0xFFu);
        return 0;

    case kCmdSysVer:
        buf_[0] = 0x00830117u;
        return 1;

    case kCmdSysStat:
        if (linkState_ == LinkState::Host) {
            buf_[0] = (1u << 24) | host_.devId;
        } else if (linkState_ == LinkState::Client) {
            buf_[0] = (5u << 24) | ((1u << client_.clNum) << 16) | client_.devId;
        } else {
            buf_[0] = 0;
        }
        return 1;

    case kCmdSlotStat:
        if (linkState_ == LinkState::Host) {
            buf_[cnt++] = 0;
            for (uint32_t i = 0; i < 4; ++i) {
                if (host_.clients[i].devId) {
                    buf_[0]++;
                    buf_[cnt++] = host_.clients[i].devId | (i << 16);
                }
            }
            return static_cast<int32_t>(cnt);
        }
        return 0;

    case kCmdLinkPwr:
        if (linkState_ == LinkState::Host) {
            buf_[0] = (host_.clients[0].devId ? 0x000000FFu : 0u) |
                      (host_.clients[1].devId ? 0x0000FF00u : 0u) |
                      (host_.clients[2].devId ? 0x00FF0000u : 0u) |
                      (host_.clients[3].devId ? 0xFF000000u : 0u);
        } else if (linkState_ == LinkState::Client) {
            buf_[0] = 0xFFFFFFFFu;
        } else {
            buf_[0] = 0;
        }
        return 1;

    case kCmdBcrdStart:
        return 0;

    case kCmdBcrdFetch:
    case kCmdBcrdStop: {
        if (pollFn_) pollFn_();
        for (size_t i = 0; i < kMaxPeers && cnt < 4 * 7; ++i) {
            if (peerBcst_[i].valid) {
                buf_[cnt++] = peerBcst_[i].deviceId;
                for (size_t w = 0; w < 6; ++w) {
                    buf_[cnt++] = peerBcst_[i].data[w];
                }
            }
        }
        return static_cast<int32_t>(cnt);
    }

    case kCmdBcstData:
        if (plen_ == 6) {
            for (size_t i = 0; i < 6; ++i) host_.bdata[i] = buf_[i];
        }
        return 0;

    case kCmdHostStart:
        if (linkState_ == LinkState::Client) {
            return -1;
        }
        if (linkState_ == LinkState::Idle) {
            const auto savedBdata = host_.bdata;
            host_ = HostState{};
            host_.bdata = savedBdata;
            host_.devId = nextDevId();
            resetUniSteadyState("hostStart");
            setLinkState(LinkState::Host, "hostStart");
            diag_.detailBudget = 400;
            RFU_LOG("HostStart devId=%04X b0=%08X b1=%08X", host_.devId, host_.bdata[0], host_.bdata[1]);
        }
        host_.txTtl = 0xFF;
        sendBroadcast();
        return 0;

    case kCmdHostStop:
        if (linkState_ == LinkState::Idle) {
            return -1;
        }
        if (linkState_ == LinkState::Host) {
            diag_.detailBudget = 400;
            for (const auto& c : host_.clients) {
                if (c.devId) return 0;
            }
            resetUniSteadyState("hostStop");
            setLinkState(LinkState::Idle, "hostStop");
        }
        return 0;

    case kCmdHostAccept:
        if (linkState_ == LinkState::Idle) {
            return -1;
        }
        if (pollFn_) pollFn_();
        for (uint32_t i = 0; i < 4; ++i) {
            if (host_.clients[i].devId) {
                buf_[cnt++] = host_.clients[i].devId | (i << 16);
            }
        }
        return static_cast<int32_t>(cnt);

    case kCmdConnect: {
        if (linkState_ == LinkState::Host) {
            RFU_LOG("CMD Connect rejected: already Host");
            return -1;
        }
        const uint16_t reqId = static_cast<uint16_t>(buf_[0] & 0xFFFFu);
        RFU_LOG("CMD Connect reqId=%04X linkState=%d", reqId, static_cast<int>(linkState_));
        bool foundMatch = false;
        for (size_t i = 0; i < kMaxPeers; ++i) {
            RFU_LOG("  peerBcst[%zu]: valid=%d devId=%04X ttl=%u",
                    i, peerBcst_[i].valid ? 1 : 0, peerBcst_[i].deviceId, peerBcst_[i].ttl);
            if (!foundMatch && peerBcst_[i].valid && peerBcst_[i].deviceId == reqId) {
                foundMatch = true;
                resetUniSteadyState("connect");
                connectingSlot_ = static_cast<uint16_t>(i);
                connectingReqId_ = reqId;
                connectingPolls_ = 0;
                setLinkState(LinkState::Connecting, "connectReq");
                RFU_LOG("CMD Connect matched slot=%u reqId=%04X -> sending ConnectReq", connectingSlot_, reqId);
                if (sendFn_) {
                    sendFn_(connectingSlot_, NetType::ConnectReq, reqId, nullptr, 0);
                }
            }
        }
        if (!foundMatch) {
            RFU_LOG("CMD Connect NO MATCH found for reqId=%04X", reqId);
        }
        return 0;
    }

    case kCmdIsConnected:
        if (pollFn_) pollFn_();
        if (linkState_ == LinkState::Host) {
            RFU_LOG("CMD IsConnected called while Host -> -1");
            return -1;
        }
        if (linkState_ == LinkState::Connecting) {
            if (++connectingPolls_ % 16 == 0 && sendFn_) {
                RFU_LOG("CMD IsConnected retry ConnectReq slot=%u reqId=%04X polls=%u",
                        connectingSlot_, connectingReqId_, connectingPolls_);
                sendFn_(connectingSlot_, NetType::ConnectReq, connectingReqId_, nullptr, 0);
            }
            buf_[0] = kConnInProgress;
            RFU_LOG("CMD IsConnected -> kConnInProgress (%08X) polls=%u", buf_[0], connectingPolls_);
        } else if (linkState_ == LinkState::Idle) {
            buf_[0] = kConnFailed;
            RFU_LOG("CMD IsConnected -> kConnFailed (%08X)", buf_[0]);
        } else {
            buf_[0] = client_.devId | (static_cast<uint32_t>(client_.clNum) << 16);
            RFU_LOG("CMD IsConnected -> Connected (%08X) devId=%04X clNum=%u",
                    buf_[0], client_.devId, client_.clNum);
        }
        return 1;

    case kCmdConnCompl:
        if (pollFn_) pollFn_();
        if (linkState_ == LinkState::Host) {
            return -1;
        }
        if (linkState_ == LinkState::Client) {
            buf_[0] = client_.devId | (static_cast<uint32_t>(client_.clNum) << 16);
        } else {
            buf_[0] = kConnCompFail;
            resetUniSteadyState("connComplFail");
            setLinkState(LinkState::Idle, "connComplFail");
        }
        return 1;

    case kCmdSendDataWait:
    case kCmdSendData: {
        if (cmd_ == kCmdSendData) diag_.cmd24++;
        else diag_.cmd25++;
        if (plen_ == 0) return 0;
        const size_t wordsToCopy = std::min<size_t>(plen_ - 1, txBuf_.buf.size());
        if (linkState_ == LinkState::Host) {
            txBuf_.byteLen = static_cast<uint8_t>(buf_[0] & 0x7Fu);
            txBuf_.buf.fill(0);
            for (size_t i = 0; i < wordsToCopy; ++i) {
                txBuf_.buf[i] = buf_[i + 1];
            }
            if (cmd_ == kCmdSendData) {
                if (txBuf_.byteLen == 1 && (wordsToCopy == 0 || (buf_[1] & 0xFFu) == 0)) {
                    if (!loggedCmd24Keepalive_) {
                        loggedCmd24Keepalive_ = true;
                        logStateTrans("cmd24Keepalive", txBuf_.byteLen, plen_);
                    }
                } else if (txBuf_.byteLen > 1) {
                    markNonUniActivity();
                    resetUniSteadyState("cmd24_ni", wordsToCopy > 0 ? buf_[1] : 0u);
                    if (!loggedCmd24Ni_) {
                        loggedCmd24Ni_ = true;
                        logStateTrans("cmd24Ni", txBuf_.byteLen, wordsToCopy > 0 ? buf_[1] : 0u);
                    }
                    if (cmd24BurstCount_ == 0) cmd24BurstStartFrame_ = diagFrame();
                    cmd24BurstCount_++;
                }
            } else {
                uint32_t w0 = wordsToCopy > 0 ? buf_[1] : 0u;
                uint32_t w1 = wordsToCopy > 1 ? buf_[2] : 0u;
                PacketKind kind = classifyPacket(true, txBuf_.byteLen, w0, w1);
                if (kind == PacketKind::Txn) {
                    enterLockstep("Txn packet sent");
                }
            }
            host_.txSeq = static_cast<uint16_t>((host_.txSeq % 16383u) + 1u);
            if (txBuf_.byteLen <= 128) {
                uint8_t mask = 0;
                const uint32_t hdr =
                    (static_cast<uint32_t>(host_.txSeq) << 16) |
                    (txBuf_.byteLen & 0xFFu);
                for (uint32_t i = 0; i < 4; ++i) {
                    const auto& c = host_.clients[i];
                    if (c.devId) {
                        mask |= static_cast<uint8_t>(1u << i);
                        sendDataPayload(c.peerSlot, NetType::HostSend, hdr,
                                        txBuf_.buf.data(), txBuf_.byteLen);
                    }
                }
                enqueueHostTx(host_.txSeq, txBuf_.byteLen, mask, txBuf_.buf);
            }
            return 0;
        } else if (linkState_ == LinkState::Client) {
            const uint8_t byteLen = static_cast<uint8_t>((buf_[0] >> (8 + client_.clNum * 5)) & 0x1Fu);
            txBuf_.byteLen = byteLen;
            txBuf_.buf.fill(0);
            for (size_t i = 0; i < wordsToCopy; ++i) txBuf_.buf[i] = buf_[i + 1];

            if (cmd_ == kCmdSendDataWait) {
                RfuTraceRecord rec1{};
                rec1.timestampNs = nowNs();
                rec1.frameNum = diagFrame();
                rec1.tpSeq = 0;
                rec1.rfuSeq = 0; // Pre-sequence assignment
                rec1.payloadLen = byteLen;
                rec1.deviceRole = 2; // Client
                rec1.packetType = static_cast<uint8_t>(NetType::ClientSend);
                rec1.eventStage = 1; // STAGE 1: CMD25_ENTRY
                rec1.clNum = client_.clNum;
                traceRing_.push(rec1);
            }
            if (cmd_ == kCmdSendData) {
                if (byteLen > 1) {
                    markNonUniActivity();
                    resetUniSteadyState("cmd24_client_ni", wordsToCopy > 0 ? buf_[1] : 0u);
                    if (!loggedCmd24Ni_) {
                        loggedCmd24Ni_ = true;
                        logStateTrans("cmd24Ni", byteLen, wordsToCopy > 0 ? buf_[1] : 0u);
                    }
                }
            } else {
                uint32_t w0 = wordsToCopy > 0 ? buf_[1] : 0u;
                uint32_t w1 = wordsToCopy > 1 ? buf_[2] : 0u;
                PacketKind kind = classifyPacket(false, byteLen, w0, w1);
                if (kind == PacketKind::Txn) {
                    enterLockstep("Txn packet sent");
                }
            }
            if (clientWindowFull()) {
                for (auto& entry : client_.txQueue) {
                    if (entry.active) {
                        uint32_t ew0 = entry.byteLen >= 4 ? entry.words[0] : 0u;
                        uint32_t ew1 = entry.byteLen >= 8 ? entry.words[1] : 0u;
                        if (isClientUniRoomPacket(entry.byteLen, ew0, ew1)) {
                            entry.active = false;
                            break;
                        }
                    }
                }
            }
            client_.txSeq = static_cast<uint8_t>((client_.txSeq % 255u) + 1u);

            RfuTraceRecord rec2{};
            rec2.timestampNs = nowNs();
            rec2.frameNum = diagFrame();
            rec2.tpSeq = 0;
            rec2.rfuSeq = client_.txSeq;
            rec2.payloadLen = byteLen;
            rec2.deviceRole = 2; // Client
            rec2.packetType = static_cast<uint8_t>(NetType::ClientSend);
            rec2.eventStage = 2; // STAGE 2: CLIENTSEND_SEQ_ASSIGN
            rec2.clNum = client_.clNum;
            traceRing_.push(rec2);

            if (byteLen <= 31) {
                const uint32_t hdr =
                    (static_cast<uint32_t>(byteLen) << 26) |
                    (static_cast<uint32_t>(client_.txSeq) << 18) |
                    (static_cast<uint32_t>(client_.clNum) << 16) |
                    client_.devId;

                sendDataPayload(client_.hostSlot, NetType::ClientSend, hdr,
                                txBuf_.buf.data(), byteLen);
                enqueueClientTx(client_.txSeq, byteLen, txBuf_.buf);

                const uint32_t pend = clientPendingCount();
                if (pend > 12) {
                    uint32_t sup = 0;
                    if (diag_.rtxLog.check(nowNs(), sup)) {
                        RFU_LOG("[RFU-TX-Q] Client send txSeq=%u pend=%u len=%u sup=%u",
                                client_.txSeq, pend, byteLen, sup);
                    }
                }
            }
            return 0;
        }
        return -1;
    }

    case kCmdRtxWait:
        diag_.cmd37++;
        if (linkState_ == LinkState::Host) {
            uint32_t w0 = txBuf_.byteLen >= 4 ? txBuf_.buf[0] : 0u;
            uint32_t w1 = txBuf_.byteLen >= 8 ? txBuf_.buf[1] : 0u;
            if (!isHostUniRoomPacket(txBuf_.byteLen, w0, w1)) {
                markNonUniActivity();
                resetUniSteadyState("host_rtx_non_uni", w0);
            }
            if (host_.txSeq == 0) {
                host_.txSeq = 1;
                if (txBuf_.byteLen <= 128) {
                    uint8_t mask = 0;
                    const uint32_t hdr =
                        (static_cast<uint32_t>(host_.txSeq) << 16) |
                        (txBuf_.byteLen & 0xFFu);
                    for (uint32_t i = 0; i < 4; ++i) {
                        const auto& c = host_.clients[i];
                        if (c.devId) {
                            mask |= static_cast<uint8_t>(1u << i);
                            sendDataPayload(c.peerSlot, NetType::HostSend, hdr,
                                            txBuf_.buf.data(), txBuf_.byteLen);
                        }
                    }
                    enqueueHostTx(host_.txSeq, txBuf_.byteLen, mask, txBuf_.buf);
                }
            }
            return 0;
        } else if (linkState_ == LinkState::Client) {
            uint32_t w0 = txBuf_.byteLen >= 4 ? txBuf_.buf[0] : 0u;
            uint32_t w1 = txBuf_.byteLen >= 8 ? txBuf_.buf[1] : 0u;
            if (!isClientUniRoomPacket(txBuf_.byteLen, w0, w1)) {
                markNonUniActivity();
                resetUniSteadyState("client_rtx_non_uni", w0);
            }
            if (client_.txSeq == 0) {
                client_.txSeq = 1;
                if (txBuf_.byteLen <= 31) {
                    const uint32_t hdr =
                        (static_cast<uint32_t>(txBuf_.byteLen) << 26) |
                        (static_cast<uint32_t>(client_.txSeq) << 18) |
                        (static_cast<uint32_t>(client_.clNum) << 16) |
                        client_.devId;
                    sendDataPayload(client_.hostSlot, NetType::ClientSend, hdr,
                                    txBuf_.buf.data(), txBuf_.byteLen);
                    enqueueClientTx(client_.txSeq, txBuf_.byteLen, txBuf_.buf);
                }
            }
            return 0;
        }
        return -1;

    case kCmdRecvData:
        diag_.cmd26++;
        if (pollFn_) pollFn_();
        if (linkState_ == LinkState::Host) {
            std::array<uint8_t, 128 * 4> tmpBuf{};
            uint32_t totalBytes = 0;
            bool replayed = false;
            buf_[cnt++] = 0;

            for (uint32_t i = 0; i < 4; ++i) {
                auto& clientSlot = host_.clients[i];
                if (!clientSlot.devId) continue;

                if (clientSlot.rx.count > 1) {
                    uint32_t sup = 0;
                    if (diag_.oooLog.check(nowNs(), sup)) {
                        RFU_LOG("[CMD26-HOST-Q] cl=%u count=%zu sup=%u",
                                i, clientSlot.rx.count, sup);
                    }
                }

                const auto* pkt = clientSlot.rx.front();
                if (pkt) {
                    const uint32_t dlen = std::min<uint32_t>(31u, pkt->len);
                    uint32_t w0 = dlen >= 4 ? readLe32(pkt->data.data()) : 0u;
                    uint32_t w1 = dlen >= 8 ? readLe32(pkt->data.data() + 4) : 0u;
                    if (dlen > 0) {
                        memcpy(&tmpBuf[totalBytes], pkt->data.data(), dlen);
                        totalBytes += dlen;
                        buf_[0] |= dlen << (8 + i * 5);
                        const PacketKind pktKind = classifyPacket(false, dlen, w0, w1);
                        if (pktKind == PacketKind::Txn) {
                            enterLockstep("Txn packet received in CMD 26");
                        } else {
                            bcastStreak_++;
                        }
                        updatePeerReplay(clientSlot.replayState, pkt->data.data(), dlen, pktKind);
                    }
                    clientSlot.rx.pop();
                } else if (canReplay(clientSlot.replayState)) {
                    const uint32_t dlen = std::min<uint32_t>(31u, static_cast<uint32_t>(clientSlot.replayState.lastRxLen));
                    if (dlen > 0 && !clientSlot.replayState.lastRxData.empty()) {
                        memcpy(&tmpBuf[totalBytes], clientSlot.replayState.lastRxData.data(), dlen);
                        totalBytes += dlen;
                        buf_[0] |= dlen << (8 + i * 5);
                        clientSlot.replayState.replayRun++;
                        replayed = true;
                        diag_.uniReplay++;
                    }
                }
            }
            for (uint32_t i = 0; i < (totalBytes + 3) / 4; ++i) {
                buf_[cnt++] = readLe32(&tmpBuf[i * 4]);
            }
            tickUniFrame();
            return static_cast<int32_t>(cnt);
        } else if (linkState_ == LinkState::Client) {
            uint32_t dlen = 0;
            bool replayed = false;

            const auto* pkt = client_.rx.front();
            if (pkt) {
                dlen = pkt->len;
                uint32_t w0 = dlen >= 4 ? readLe32(pkt->data.data()) : 0u;
                uint32_t w1 = dlen >= 8 ? readLe32(pkt->data.data() + 4) : 0u;
                buf_[cnt++] = dlen;
                for (uint32_t i = 0; i < (dlen + 3) / 4; ++i) {
                    buf_[cnt++] = readLe32(&pkt->data[i * 4]);
                }
                const PacketKind pktKind = classifyPacket(true, dlen, w0, w1);
                if (pktKind == PacketKind::Txn) {
                    enterLockstep("Txn packet received in CMD 26");
                } else {
                    bcastStreak_++;
                }
                updatePeerReplay(client_.replayState, pkt->data.data(), dlen, pktKind);
                client_.rx.pop();
            } else if (canReplay(client_.replayState)) {
                dlen = static_cast<uint32_t>(client_.replayState.lastRxLen);
                buf_[cnt++] = dlen;
                if (dlen > 0 && !client_.replayState.lastRxData.empty()) {
                    for (uint32_t i = 0; i < (dlen + 3) / 4; ++i) {
                        buf_[cnt++] = readLe32(&client_.replayState.lastRxData[i * 4]);
                    }
                }
                client_.replayState.replayRun++;
                replayed = true;
                diag_.uniReplay++;
            } else {
                buf_[cnt++] = 0;
            }
            tickUniFrame();
            return static_cast<int32_t>(cnt);
        }
        return 0;

    case kCmdWait:
        diag_.cmd27++;
        return 0;

    case kCmdDisconnect:
        if (linkState_ == LinkState::Client) {
            if (sendFn_) {
                sendFn_(client_.hostSlot, NetType::Disconnect,
                        client_.devId | (static_cast<uint32_t>(client_.clNum) << 16), nullptr, 0);
            }
            client_ = ClientState{};
            resetUniSteadyState("cmdDisconnect");
            setLinkState(LinkState::Idle, "cmdDisconnect");
        } else if (linkState_ == LinkState::Host) {
            bool anyLeft = false;
            for (uint32_t i = 0; i < 4; ++i) {
                if ((buf_[0] & (1u << i)) && host_.clients[i].devId) {
                    if (sendFn_) {
                        sendFn_(host_.clients[i].peerSlot, NetType::Disconnect,
                                host_.clients[i].devId | (i << 16), nullptr, 0);
                    }
                    host_.clients[i] = HostClientSlot{};
                    clearHostClientTxMask(i);
                }
                if (host_.clients[i].devId) anyLeft = true;
            }
            if (!anyLeft) {
                resetUniSteadyState("cmdDisconnectHost");
            }
            updatePingTarget();
        }
        return 0;

    default:
        return 0;
    }
}

bool RfuAdapter::hasDataAvailable() const {
    if (linkState_ == LinkState::Client) {
        return !client_.rx.empty();
    }
    if (linkState_ == LinkState::Host) {
        for (const auto& c : host_.clients) {
            if (c.devId && !c.rx.empty()) return true;
        }
    }
    return false;
}

uint32_t RfuAdapter::onTransfer32(uint32_t sentValue) {
    uint32_t retval = 0x80000000u;

    switch (comState_) {
    case ComState::Reset:
        retval = 0;
        if ((sentValue & 0xFFFFu) == 0x494Eu) {
            active_ = true;
            comState_ = ComState::Handshake;
            logStateTrans("rfuHandshakeStart", sentValue, 0);
            RFU_LOG("XFER Reset->Handshake sent=%08X", sentValue);
        } else {
            RFU_LOG("XFER Reset ignored sent=%08X", sentValue);
        }
        break;

    case ComState::Handshake:
        if (sentValue == 0xB0BB8001u) {
            comState_ = ComState::WaitCmd;
            logStateTrans("rfuWaitCmd", sentValue, 0);
        }
        retval = (sentValue << 16) | ((~prevData_) & 0xFFFFu);
        RFU_LOG("XFER Handshake sent=%08X prev=%08X ret=%08X nextCom=%d",
                sentValue, prevData_, retval, static_cast<int>(comState_));
        break;

    case ComState::WaitCmd:
        if ((sentValue >> 16) == 0x9966u) {
            plen_ = (sentValue >> 8) & 0xFFu;
            cmd_ = static_cast<uint8_t>(sentValue & 0xFFu);
            cnt_ = 0;
            if (plen_ == 0) {
                const int32_t ret = processCommand();
                const bool hostAcceptUnchanged =
                    (cmd_ == kCmdHostAccept && (ret == 0 || (ret == 1 && buf_[0] == lastHostAcceptLog_)));
                if (cmd_ == kCmdHostAccept) {
                    lastHostAcceptLog_ = (ret == 1) ? buf_[0] : 0xFFFFFFFFu;
                }
                const bool recvIdleUnchanged = (cmd_ == kCmdRecvData && ret <= 1 && lastRecvLog_ <= 1);
                if (cmd_ == kCmdRecvData) {
                    lastRecvLog_ = (ret > 0) ? static_cast<uint32_t>(ret) : 0u;
                }
                const bool skipNoise =
                    (cmd_ == kCmdBcrdFetch && ret == 0) ||
                    hostAcceptUnchanged ||
                    recvIdleUnchanged ||
                    (cmd_ == kCmdLinkPwr) ||
                    (cmd_ == kCmdInit1 || cmd_ == kCmdInit2 || cmd_ == kCmdSysVer);
                const bool isDataCmd = (cmd_ == kCmdRecvData || cmd_ == kCmdRtxWait || cmd_ == kCmdWait);
                const bool logDetail = isDataCmd
                    ? (linkState_ != LinkState::Idle && diag_.detailBudget > 0 && !recvIdleUnchanged)
                    : (!skipNoise && (linkState_ != LinkState::Idle || cmd_ == kCmdHostStop ||
                                      cmd_ == kCmdIsConnected || cmd_ == kCmdConnCompl ||
                                      cmd_ == kCmdDisconnect || ret < 0));
                if (logDetail) {
                    if (isDataCmd && diag_.detailBudget > 0) diag_.detailBudget--;
                    RFU_LOG("CMD %02X plen=0 f=%u cyc=%u ret=%d b0=%08X q=%u txSeq=%u txPend=%u link=%d",
                            cmd_, diagFrame(), diagCycles(), ret, ret > 0 ? buf_[0] : 0u,
                            diagQueueDepth(),
                            linkState_ == LinkState::Host ? host_.txSeq : client_.txSeq,
                            linkState_ == LinkState::Host ? hostPendingCount() : clientPendingCount(),
                            static_cast<int>(linkState_));
                }
                if (ret < 0) {
                    comState_ = ComState::RespErr;
                    cmd_ = static_cast<uint8_t>(-ret);
                    plen_ = 1;
                } else {
                    comState_ = ComState::RespCmd;
                    plen_ = static_cast<uint32_t>(ret);
                }
            } else {
                comState_ = ComState::WaitDat;
            }
        }
        break;

    case ComState::WaitDat:
        if (cnt_ < buf_.size()) {
            buf_[cnt_++] = sentValue;
        } else {
            cnt_++;
        }
        if (cnt_ >= plen_) {
            const uint32_t arg0 = buf_[0];
            const int32_t ret = processCommand();
            const bool sendIdleNoise =
                (cmd_ == kCmdSendData && plen_ == 1 && arg0 == 1 && lastSendLog_ == 1);
            if (cmd_ == kCmdSendData) {
                lastSendLog_ = (plen_ == 1) ? arg0 : 0xFFFFFFFFu;
            }
            const bool isDataCmd = (cmd_ == kCmdSendData || cmd_ == kCmdSendDataWait);
            const bool logDetail = isDataCmd
                ? (linkState_ != LinkState::Idle && !sendIdleNoise &&
                   diagShouldTrace(cmd_ == kCmdSendData))
                : (!sendIdleNoise && (linkState_ != LinkState::Idle || cmd_ != kCmdBcstData));
            if (logDetail) {
                RFU_LOG("CMD %02X plen=%u f=%u cyc=%u w0=%08X w1=%08X ret=%d b0=%08X q=%u txSeq=%u txPend=%u link=%d",
                        cmd_, plen_, diagFrame(), diagCycles(), arg0,
                        plen_ > 1 ? buf_[1] : 0u, ret,
                        ret > 0 ? buf_[0] : 0u, diagQueueDepth(),
                        linkState_ == LinkState::Host ? host_.txSeq : client_.txSeq,
                        linkState_ == LinkState::Host ? hostPendingCount() : clientPendingCount(),
                        static_cast<int>(linkState_));
            }
            if (ret < 0) {
                comState_ = ComState::RespErr;
                cmd_ = static_cast<uint8_t>(-ret);
                plen_ = 1;
            } else {
                comState_ = ComState::RespCmd;
                plen_ = static_cast<uint32_t>(ret);
            }
            cnt_ = 0;
        }
        break;

    case ComState::RespCmd:
        retval = 0x99660080u | cmd_ | (plen_ << 8);
        if (cmd_ == kCmdWait || cmd_ == kCmdRtxWait || cmd_ == kCmdSendDataWait) {
            comState_ = ComState::WaitEvent;
            lastWaitCmd_ = cmd_;
            waitCompletedLocally_ = false;
            diag_.waitStartNs = nowNs();
            const uint32_t curF = diagFrame();
            diag_.waitStartFrame = curF;
            constexpr uint32_t kMinWaitFrames = 180u;
            const uint32_t effectiveTimeoutFrames = timeoutFrames_ > 0
                ? std::max<uint32_t>(timeoutFrames_, kMinWaitFrames)
                : 0u;
            timeoutCycles_ = effectiveTimeoutFrames * kCyclesPerFrame;
            respTimeoutCycles_ = std::max<uint32_t>(rtxMax_, kMinWaitFrames) * kCyclesPerFrame;
            const uint32_t qDepth = diagQueueDepth();
            if (cmd_ == kCmdWait) {
                waitEventHoldoffCycles_ = hasDataAvailable()
                    ? kWaitEventHoldoffCycles
                    : kCyclesPerFrame;
            } else if (steadyUniActive_ && flagUniSubframeHoldoff_) {
                if (qDepth > 4u) {
                    waitEventHoldoffCycles_ = kCyclesPerFrame / 3u;
                } else if (lastUniFrame_ == curF) {
                    waitEventHoldoffCycles_ = kCyclesPerFrame;
                } else {
                    waitEventHoldoffCycles_ = kCyclesPerFrame / 2u;
                }
            } else if (steadyUniActive_) {
                waitEventHoldoffCycles_ = (lastUniFrame_ == curF)
                    ? kCyclesPerFrame
                    : kWaitEventHoldoffCycles;
            } else {
                waitEventHoldoffCycles_ = (qDepth > 1u)
                    ? kBurstDrainHoldoffCycles
                    : kWaitEventHoldoffCycles;
            }
        } else {
            comState_ = plen_ ? ComState::RespDat : ComState::WaitCmd;
        }
        break;

    case ComState::RespDat:
        retval = buf_[cnt_++];
        if (cnt_ >= plen_) {
            comState_ = ComState::WaitCmd;
        }
        break;

    case ComState::WaitEvent:
    case ComState::WaitResp:
        RFU_LOG("XFER unexpected while wait com=%d sent=%08X", static_cast<int>(comState_), sentValue);
        break;

    case ComState::RespErr:
        RFU_LOG("RESP ERR cmd=%02X", cmd_);
        retval = 0x996601EEu;
        comState_ = ComState::RespErr2;
        break;

    case ComState::RespErr2:
        retval = cmd_;
        comState_ = ComState::WaitCmd;
        break;
    }

    prevData_ = sentValue;
    if (sio_) {
        sio_->siocnt |= 0x0004u;
        prevSiocnt_ = sio_->siocnt;
    }
    if (active_) {
        const bool waiting = (comState_ == ComState::WaitEvent || comState_ == ComState::WaitResp);
        scheduleTick(waiting ? kWaitTickCycles : kIdleTickCycles);
    }
    return retval;
}

void RfuAdapter::frameUpdate() {
    if (comState_ == ComState::Reset) return;

    if (negotiationLockout_ > 0) {
        negotiationLockout_--;
    }

    if (linkState_ != LinkState::Idle && !steadyUniActive_) {
        if (++tradeLogFrame_ >= 60) {
            tradeLogFrame_ = 0;
            const uint32_t q = diagQueueDepth();
            const uint32_t delayMs = static_cast<uint32_t>(diag_.waitTotalUs / 1000ULL);
            RFU_LOG("[RFU-Trade] Queue depth: %d, delayMs: %d", static_cast<int>(q), static_cast<int>(delayMs));
        }
    } else {
        tradeLogFrame_ = 0;
    }

    for (auto& bcst : peerBcst_) {
        if (bcst.valid && --bcst.ttl == 0) {
            bcst.valid = false;
        }
    }

    if (linkState_ == LinkState::Host) {
        if (++host_.txTtl >= kBroadcastIntervalFrames) {
            host_.txTtl = 0;
            sendBroadcast();
        }
        bool expiredAny = false;
        bool anyLeft = false;
        for (uint32_t i = 0; i < 4; ++i) {
            if (host_.clients[i].devId && ++host_.clients[i].ttlFrames >= 1800) {
                host_.clients[i] = HostClientSlot{};
                clearHostClientTxMask(i);
                expiredAny = true;
            }
            if (host_.clients[i].devId) anyLeft = true;
        }
        if (expiredAny) {
            if (!anyLeft) {
                resetUniSteadyState("hostClientTimeout");
            }
            updatePingTarget();
        }
    }
}

void RfuAdapter::processRetransmits(uint32_t cycles) {
    if (cycles == 0) return;
    if (linkState_ == LinkState::Host) {
        const uint32_t baseRto = currentRtoCycles(host_.srttUs, host_.rttvarUs);
        uint32_t sentThisTick = 0;
        for (auto& entry : host_.txQueue) {
            if (!entry.active) continue;
            if (entry.rtxCount >= kMaxRtxCount) {
                RFU_LOG("[RFU-RTX] Pruning unACKed Host entry seq=%u after %u retries", entry.seq, entry.rtxCount);
                entry.active = false;
                continue;
            }
            if (entry.pendingSlots == 0 || entry.byteLen > 128) {
                entry.active = false;
                continue;
            }
            entry.ageCycles += cycles;
            const uint32_t entryRto =
                std::min<uint32_t>(kMaxRtoCycles, baseRto << std::min<uint8_t>(entry.rtxCount, 2));
            if (entry.ageCycles >= entryRto && sentThisTick < 2) {
                const uint64_t ageMs = entry.firstSentNs > 0 ? (nowNs() - entry.firstSentNs) / 1000000ULL : 0ULL;
                entry.ageCycles = 0;
                if (entry.rtxCount < 255) entry.rtxCount++;
                if (entry.rtxCount == 1) {
                    host_.rttvarUs = std::min<uint32_t>(host_.rttvarUs + 25000u, 150000u);
                }
                diag_.rtxCount++;
                sentThisTick++;
                uint32_t sup = 0;
                if (diag_.rtxLog.check(nowNs(), sup)) {
                    RFU_LOG("RTX Host f=%u seq=%u len=%u cnt=%u ageMs=%llu rtoMs=%.1f txPend=%u sup=%u",
                            diagFrame(), entry.seq, entry.byteLen, entry.rtxCount,
                            static_cast<unsigned long long>(ageMs),
                            (static_cast<double>(entryRto) * 1000.0) / 16777216.0,
                            hostPendingCount(), sup);
                }
                const uint32_t hdr =
                    (static_cast<uint32_t>(entry.seq) << 16) |
                    (entry.byteLen & 0xFFu);
                for (uint32_t i = 0; i < 4; ++i) {
                    if ((entry.pendingSlots & (1u << i)) == 0) continue;
                    if (!host_.clients[i].devId) {
                        entry.pendingSlots &= static_cast<uint8_t>(~(1u << i));
                        continue;
                    }
                    sendDataPayload(host_.clients[i].peerSlot, NetType::HostSend, hdr,
                                    entry.words.data(), entry.byteLen);
                }
                if (entry.pendingSlots == 0) {
                    entry.active = false;
                }
            }
        }
    } else if (linkState_ == LinkState::Client) {
        const uint32_t baseRto = currentRtoCycles(client_.srttUs, client_.rttvarUs);
        uint32_t sentThisTick = 0;
        for (auto& entry : client_.txQueue) {
            if (!entry.active) continue;
            if (entry.rtxCount >= kMaxRtxCount) {
                RFU_LOG("[RFU-RTX] Pruning unACKed Client entry seq=%u after %u retries", entry.seq, entry.rtxCount);
                entry.active = false;
                continue;
            }
            if (entry.byteLen > 31) {
                entry.active = false;
                continue;
            }
            if (steadyUniActive_) {
                uint32_t ew0 = entry.byteLen >= 4 ? entry.words[0] : 0u;
                uint32_t ew1 = entry.byteLen >= 8 ? entry.words[1] : 0u;
                if (isClientUniRoomPacket(entry.byteLen, ew0, ew1) && entry.rtxCount >= 1) {
                    entry.active = false;
                    continue;
                }
            }
            entry.ageCycles += cycles;
            const uint32_t entryRto =
                std::min<uint32_t>(kMaxRtoCycles, baseRto << std::min<uint8_t>(entry.rtxCount, 2));
            if (entry.ageCycles >= entryRto && sentThisTick < 2) {
                const uint64_t ageMs = entry.firstSentNs > 0 ? (nowNs() - entry.firstSentNs) / 1000000ULL : 0ULL;
                entry.ageCycles = 0;
                if (entry.rtxCount < 255) entry.rtxCount++;
                if (entry.rtxCount == 1) {
                    client_.rttvarUs = std::min<uint32_t>(client_.rttvarUs + 25000u, 150000u);
                }
                diag_.rtxCount++;
                sentThisTick++;
                uint32_t sup = 0;
                if (diag_.rtxLog.check(nowNs(), sup)) {
                    RFU_LOG("RTX Client f=%u seq=%u len=%u cnt=%u ageMs=%llu rtoMs=%.1f txPend=%u sup=%u",
                            diagFrame(), entry.seq, entry.byteLen, entry.rtxCount,
                            static_cast<unsigned long long>(ageMs),
                            (static_cast<double>(entryRto) * 1000.0) / 16777216.0,
                            clientPendingCount(), sup);
                }
                const uint32_t hdr =
                    (static_cast<uint32_t>(entry.byteLen) << 26) |
                    (static_cast<uint32_t>(entry.seq) << 18) |
                    (static_cast<uint32_t>(client_.clNum) << 16) |
                    client_.devId;
                sendDataPayload(client_.hostSlot, NetType::ClientSend, hdr,
                                entry.words.data(), entry.byteLen);
            }
        }
    }
}

void RfuAdapter::pollNow() {
    if (!sio_ || !active_) return;
    if (comState_ == ComState::WaitEvent || comState_ == ComState::WaitResp) {
        processRetransmits(0);
        processWaitState(0);
        diagMaybeLogSummary();
        if (active_ && comState_ != ComState::Reset) {
            int32_t nextCycles = kIdleTickCycles;
            if (comState_ == ComState::WaitResp) {
                nextCycles = kWaitTickCycles;
            } else if (comState_ == ComState::WaitEvent) {
                nextCycles = (waitEventHoldoffCycles_ > 0)
                                 ? std::min<int32_t>(kWaitTickCycles, static_cast<int32_t>(waitEventHoldoffCycles_))
                                 : kWaitTickCycles;
            }
            scheduleTick(nextCycles);
        }
    }
}

void RfuAdapter::processWaitState(uint32_t cycles) {
    if (!sio_ || inProcessWait_) return;
    struct WaitGuard {
        bool& flag;
        explicit WaitGuard(bool& f) : flag(f) { flag = true; }
        ~WaitGuard() { flag = false; }
    } guard(inProcessWait_);

    if (comState_ == ComState::WaitEvent) {
        if (pollFn_) pollFn_();

        if (timeoutFrames_ > 0) {
            timeoutCycles_ -= std::min(cycles, timeoutCycles_);
        }
        if (rtxMax_ > 0) {
            respTimeoutCycles_ -= std::min(cycles, respTimeoutCycles_);
        }
        if (waitEventHoldoffCycles_ > 0) {
            waitEventHoldoffCycles_ -= std::min(cycles, waitEventHoldoffCycles_);
        }
        if (hasDataAvailable()) {
            waitEventHoldoffCycles_ = 0;
        }

        if (comState_ == ComState::WaitEvent && waitEventHoldoffCycles_ == 0 &&
            (sio_->siocnt & 0x0001u) == 0) {
            bool hasActiveClients = false;
            if (linkState_ == LinkState::Host) {
                for (const auto& c : host_.clients) {
                    if (c.devId) {
                        hasActiveClients = true;
                        break;
                    }
                }
            }
            if (linkState_ == LinkState::Idle) {
                RFU_LOG("WaitEvent->WaitResp kRespDisconnect (Idle) f=%u cyc=%u siocnt=%04X",
                        diagFrame(), diagCycles(), sio_->siocnt);
                buf_[0] = 0x99660000u | (1u << 8) | kRespDisconnect;
                buf_[1] = 0xFu;
                buf_[2] = 0x80000000u;
                cnt_ = 0;
                plen_ = 3;
                comState_ = ComState::WaitResp;
            } else if (hasDataAvailable()) {
                diag_.waitResp++;
                waitCompletedLocally_ = false;
                const uint64_t now = nowNs();
                const uint64_t waitUs = (diag_.waitStartNs > 0 && now >= diag_.waitStartNs)
                    ? (now - diag_.waitStartNs) / 1000ULL
                    : 0ULL;
                const uint32_t curF = diagFrame();
                if (steadyUniActive_) {
                    lastUniFrame_ = curF;
                }
                const uint32_t df = curF >= diag_.waitStartFrame ? (curF - diag_.waitStartFrame) : 0u;
                diag_.waitTotalUs += waitUs;
                diag_.waitMaxUs = std::max(diag_.waitMaxUs, waitUs);
                diag_.waitSamples++;
                if (diagShouldTrace(waitUs > 250000ULL)) {
                    RFU_LOG("XCHG WAIT_DONE f=%u df=%u link=%d waitMs=%.2f q=%u txPend=%u",
                            curF, df, static_cast<int>(linkState_),
                            static_cast<double>(waitUs) / 1000.0,
                            diagQueueDepth(),
                            linkState_ == LinkState::Host ? hostPendingCount() : clientPendingCount());
                    RfuTraceRecord rec{};
                    rec.timestampNs = now;
                    rec.frameNum = curF;
                    rec.tpSeq = 0;
                    rec.rfuSeq = 0;
                    rec.payloadLen = 0;
                    rec.deviceRole = (linkState_ == LinkState::Host) ? 1 : 2;
                    rec.packetType = 0;
                    rec.eventStage = 9; // STAGE 9: WAIT_DONE
                    rec.clNum = 0;
                    traceRing_.push(rec);
                    traceRing_.dumpTrace("WAIT_DONE > 250ms");
                }
                buf_[0] = 0x99660000u | kRespData;
                buf_[1] = 0x80000000u;
                cnt_ = 0;
                plen_ = 2;
                comState_ = ComState::WaitResp;
            } else {
                const bool canLocalW = canLocalWait() && (lastWaitCmd_ == kCmdSendDataWait || lastWaitCmd_ == kCmdRtxWait);
                const bool canLocal27 = canLocalCmd27() && (lastWaitCmd_ == kCmdWait);
                if (canLocalW || canLocal27) {
                    waitCompletedLocally_ = true;
                    diag_.waitLocal++;
                    const uint32_t curF = diagFrame();
                    if (steadyUniActive_) {
                        lastUniFrame_ = curF;
                    }
                    buf_[0] = 0x99660000u | kRespData;
                    buf_[1] = 0x80000000u;
                    cnt_ = 0;
                    plen_ = 2;
                    comState_ = ComState::WaitResp;
                } else if (timeoutFrames_ > 0 && timeoutCycles_ == 0 &&
                           !steadyUniActive_ &&
                           !(linkState_ == LinkState::Host && hasActiveClients) &&
                           linkState_ != LinkState::Client) {
                    RFU_LOG("WaitEvent->WaitResp kRespTimeout f=%u cyc=%u siocnt=%04X",
                            diagFrame(), diagCycles(), sio_->siocnt);
                    buf_[0] = 0x99660000u | kRespTimeout;
                    buf_[1] = 0x80000000u;
                    cnt_ = 0;
                    plen_ = 2;
                    comState_ = ComState::WaitResp;
                }
            }
        }
    }

    if (comState_ == ComState::WaitResp) {
        if ((sio_->siocnt & 0x000Cu) == 0 && (sio_->siocnt & 0x0080u) && (sio_->siocnt & 0x0001u) == 0) {
            const uint32_t word = buf_[cnt_++];
            GBASIONormal32FinishTransfer(sio_, word, 0);
            prevSiocnt_ = sio_->siocnt;
            if (cnt_ >= plen_) {
                comState_ = ComState::WaitCmd;
                if (diag_.detailBudget > 0) {
                    diag_.detailBudget--;
                    RFU_LOG("WaitResp send done f=%u cyc=%u lastWord=%08X", diagFrame(), diagCycles(), word);
                }
            }
        }
    }
}

bool RfuAdapter::onNetReceive(uint16_t senderSlot, NetType type, uint32_t headerWord,
                              const uint8_t* payload, size_t payloadLen, uint32_t tpSeq) {
    bool wakeWaiter = false;
    if (type != NetType::Broadcast && type != NetType::ClientAck && type != NetType::HostAck &&
        type != NetType::HostSend && type != NetType::ClientSend &&
        type != NetType::Ping && type != NetType::Pong) {
        RFU_LOG("NetRecv from=%u type=%u hdr=%08X len=%zu link=%d",
                senderSlot, static_cast<unsigned>(type), headerWord, payloadLen, static_cast<int>(linkState_));
    }
    switch (type) {
    case NetType::Broadcast:
        if (senderSlot < kMaxPeers && payloadLen >= 24) {
            auto& entry = peerBcst_[senderSlot];
            const bool changed = !entry.valid || entry.deviceId != static_cast<uint16_t>(headerWord & 0xFFFFu);
            entry.deviceId = static_cast<uint16_t>(headerWord & 0xFFFFu);
            entry.valid = true;
            entry.ttl = 0xFF;
            for (size_t i = 0; i < 6; ++i) {
                entry.data[i] = readBe32(&payload[i * 4]);
            }
            if (changed) {
                RFU_LOG("NetRecv Broadcast from=%u devId=%04X b0=%08X b1=%08X",
                        senderSlot, entry.deviceId, entry.data[0], entry.data[1]);
            }
        }
        break;

    case NetType::ConnectReq:
        RFU_LOG("NetRecv ConnectReq fromSlot=%u linkState=%d", senderSlot, static_cast<int>(linkState_));
        if (linkState_ == LinkState::Host) {
            for (uint32_t i = 0; i < 4; ++i) {
                if (host_.clients[i].devId && host_.clients[i].peerSlot == senderSlot) {
                    RFU_LOG("  ConnectReq re-ACKing existing client slot=%u devId=%04X", i, host_.clients[i].devId);
                    if (sendFn_) {
                        sendFn_(senderSlot, NetType::ConnectAck,
                                host_.clients[i].devId | (i << 16), nullptr, 0);
                    }
                    updatePingTarget();
                    return false;
                }
            }
            for (uint32_t i = 0; i < 4; ++i) {
                if (!host_.clients[i].devId) {
                    const uint16_t newId = nextDevId();
                    host_.clients[i] = HostClientSlot{};
                    host_.clients[i].devId = newId;
                    host_.clients[i].peerSlot = senderSlot;
                    logStateTrans("hostAcceptClient", i, newId);
                    RFU_LOG("  ConnectReq accepted new client slot=%u devId=%04X peerSlot=%u -> sending ConnectAck",
                            i, newId, senderSlot);
                    updatePingTarget();
                    if (sendFn_) {
                        sendFn_(senderSlot, NetType::ConnectAck, newId | (i << 16), nullptr, 0);
                    }
                    return false;
                }
            }
            RFU_LOG("  ConnectReq rejected: host client slots full -> sending ConnectNack");
            if (sendFn_) {
                sendFn_(senderSlot, NetType::ConnectNack, 0, nullptr, 0);
            }
        } else {
            RFU_LOG("  ConnectReq rejected: receiver is not Host (linkState=%d) -> sending ConnectNack", static_cast<int>(linkState_));
            if (sendFn_) {
                sendFn_(senderSlot, NetType::ConnectNack, 0, nullptr, 0);
            }
        }
        break;

    case NetType::ConnectAck:
        RFU_LOG("NetRecv ConnectAck fromSlot=%u linkState=%d hdr=%08X", senderSlot, static_cast<int>(linkState_), headerWord);
        if (linkState_ == LinkState::Connecting) {
            client_ = ClientState{};
            client_.devId = static_cast<uint16_t>(headerWord & 0xFFFFu);
            client_.clNum = static_cast<uint16_t>(headerWord >> 16);
            client_.hostSlot = senderSlot;
            resetUniSteadyState("connectAck");
            setLinkState(LinkState::Client, "connectAck");
            RFU_LOG("  ConnectAck accepted! client_.devId=%04X clNum=%u hostSlot=%u -> linkState=Client",
                    client_.devId, client_.clNum, client_.hostSlot);
            diag_.detailBudget = 400;
        } else {
            RFU_LOG("  ConnectAck IGNORED because linkState=%d (expected Connecting=2)", static_cast<int>(linkState_));
        }
        break;

    case NetType::ConnectNack:
        RFU_LOG("NetRecv ConnectNack fromSlot=%u linkState=%d", senderSlot, static_cast<int>(linkState_));
        if (linkState_ == LinkState::Connecting) {
            resetUniSteadyState("connectNack");
            setLinkState(LinkState::Idle, "connectNack");
        }
        break;

    case NetType::Disconnect:
        if (linkState_ == LinkState::Host) {
            const uint32_t clNum = (headerWord >> 16) & 0x3u;
            const uint16_t devId = static_cast<uint16_t>(headerWord & 0xFFFFu);
            if (devId != 0 && host_.clients[clNum].devId == devId) {
                host_.clients[clNum] = HostClientSlot{};
                clearHostClientTxMask(clNum);
            } else {
                for (uint32_t i = 0; i < 4; ++i) {
                    if (host_.clients[i].devId && host_.clients[i].peerSlot == senderSlot) {
                        host_.clients[i] = HostClientSlot{};
                        clearHostClientTxMask(i);
                    }
                }
            }
            bool anyLeft = false;
            for (const auto& c : host_.clients) {
                if (c.devId) {
                    anyLeft = true;
                    break;
                }
            }
            if (!anyLeft) {
                resetUniSteadyState("netDisconnectHost");
            }
            updatePingTarget();
        } else if (linkState_ == LinkState::Client && senderSlot == client_.hostSlot) {
            client_ = ClientState{};
            resetUniSteadyState("netDisconnect");
            setLinkState(LinkState::Idle, "netDisconnect");
            wakeWaiter = true;
            if (active_ && comState_ == ComState::WaitEvent) {
                scheduleTick(waitEventHoldoffCycles_ > 0
                                 ? static_cast<int32_t>(waitEventHoldoffCycles_)
                                 : 16);
            }
        }
        break;

    case NetType::HostSend:
        if (linkState_ == LinkState::Client && senderSlot == client_.hostSlot) {
            const uint32_t blen = std::min<uint32_t>(headerWord & 0xFFu, static_cast<uint32_t>(payloadLen));
            const uint16_t seq = static_cast<uint16_t>((headerWord >> 16) & 0xFFFFu);
            if (blen <= 128) {
                const uint32_t w0 = (blen >= 4 && payload) ? readLe32(payload) : 0u;
                const uint32_t w1 = (blen >= 8 && payload) ? readLe32(payload + 4) : 0u;
                const PacketKind pk = classifyPacket(true, blen, w0, w1);
                if (pk == PacketKind::Txn) {
                    enterLockstep("HostSend Txn received in onNetReceive");
                }
                const bool isUni = (pk != PacketKind::Txn) && isHostUniRoomPacket(blen, w0, w1);
                RFU_LOG("[RFU-QUEUE-POLICY] seq=%u pk=%d isUni=%d q=%zu ack=%u",
                        seq, static_cast<int>(pk), isUni ? 1 : 0, client_.rx.count, client_.lastHostSeq);
                static bool s_lastHostPktWasUni = true;
                bool logAudit = false;
                if (!isUni) {
                    logAudit = true;
                    s_lastHostPktWasUni = false;
                } else if (!s_lastHostPktWasUni) {
                    logAudit = true;
                    s_lastHostPktWasUni = true;
                }
                if (logAudit) {
                    char hexBuf[512];
                    int pos = 0;
                    const size_t wordCount = std::min<size_t>((blen + 3) / 4, 20);
                    for (size_t i = 0; i < wordCount && pos < 480; ++i) {
                        uint32_t wVal = 0;
                        for (size_t b = 0; b < 4 && (i * 4 + b) < blen; ++b) {
                            wVal |= (static_cast<uint32_t>(payload[i * 4 + b]) << (b * 8));
                        }
                        pos += snprintf(hexBuf + pos, sizeof(hexBuf) - pos, " w%zu=%08X", i, wVal);
                    }
                    RFU_LOG("[PKT-AUDIT-HS] seq=%u len=%u pk=%d isUni=%d%s", seq, blen, static_cast<int>(pk), isUni ? 1 : 0, hexBuf);
                }
                uint32_t sup = 0;
                if (diag_.rtxLog.check(nowNs(), sup)) {
                    RFU_LOG("[RFU-CLASSIFY-HS] len=%u w0=%08X w1=%08X pk=%d isUni=%d q=%zu sup=%u",
                            blen, w0, w1, static_cast<int>(pk), isUni ? 1 : 0, client_.rx.count, sup);
                }
                const size_t maxCap = isUni ? kUniMaxRxQueue : kMaxPktQueue;
                const bool dropOldest = isUni;
                const int res = acceptOrderedPacket(
                    client_.rx, client_.lastHostSeq, 16383u, seq, payload, static_cast<uint16_t>(blen),
                    maxCap, dropOldest, diag_.uniCoalesced);
                RFU_LOG("[TP-RX] tpSeq=%u rfuSeq=%u len=%u w0=%08X w1=%08X pk=%d ordering=%s lastHostSeq=%u",
                        tpSeq, seq, blen, w0, w1, static_cast<int>(pk),
                        (res == 1 ? "in_order" : (res == 0 ? "ooo" : (res == 2 ? "dup" : "queue_full"))),
                        client_.lastHostSeq);
                diag_.maxQ = std::max(diag_.maxQ, diagQueueDepth());
                if (res >= 0) {
                    if (sendFn_) {
                        const uint16_t ackSeq = client_.lastHostSeq;
                        const uint32_t ackHdr =
                            (static_cast<uint32_t>(ackSeq & 0x3FFFu) << 18) |
                            (static_cast<uint32_t>(client_.clNum) << 16) |
                            client_.devId;
                        sendFn_(senderSlot, NetType::ClientAck, ackHdr, nullptr, 0);
                    }
                    const uint32_t w0 = (blen >= 4 && payload) ? readLe32(payload) : 0u;
                    const uint32_t w1 = (blen >= 8 && payload) ? readLe32(payload + 4) : 0u;
                    if (res == 1) {
                        diag_.rxData++;
                        if (!isUni && blen > 0) {
                            client_.lastRxWasUni = false;
                            markNonUniActivity();
                            resetUniSteadyState("client_rx_non_uni", w0);
                        } else if (isUni) {
                            client_.lastRxWasUni = true;
                            onIdlePacketSeen();
                        }
                        wakeWaiter = true;
                        if (diagShouldTrace(diagQueueDepth() > 1)) {
                            RFU_LOG("XCHG RX_DATA HostSend f=%u seq=%u last=%u len=%u w0=%08X w1=%08X q=%u com=%d",
                                    diagFrame(), seq, client_.lastHostSeq, blen, w0, w1,
                                    diagQueueDepth(), static_cast<int>(comState_));
                        }
                        if (active_ && comState_ == ComState::WaitEvent) {
                            waitEventHoldoffCycles_ = 0;
                            scheduleTick(16);
                        }
                    } else if (res == 0) {
                        diag_.rxOoo++;
                        if (!isUni && blen > 0) {
                            client_.lastRxWasUni = false;
                            markNonUniActivity();
                            resetUniSteadyState("client_rx_ooo_non_uni", w0);
                        }
                        uint32_t sup = 0;
                        if (diag_.oooLog.check(nowNs(), sup)) {
                            RFU_LOG("XCHG RX_OOO HostSend f=%u seq=%u last=%u len=%u q=%u sup=%u",
                                    diagFrame(), seq, client_.lastHostSeq, blen, diagQueueDepth(), sup);
                        }
                    } else {
                        diag_.rxDup++;
                        uint32_t sup = 0;
                        if (diag_.dupLog.check(nowNs(), sup)) {
                            RFU_LOG("XCHG RX_DUP HostSend f=%u seq=%u last=%u len=%u q=%u sup=%u",
                                    diagFrame(), seq, client_.lastHostSeq, blen, diagQueueDepth(), sup);
                        }
                    }
                } else {
                    diag_.qDrops++;
                    RFU_LOG("CLIENT PKT QUEUE FULL f=%u seq=%04X lastSeq=%04X",
                            diagFrame(), seq, client_.lastHostSeq);
                }
            }
        }
        break;

    case NetType::ClientSend:
        if (linkState_ == LinkState::Host) {
            const uint16_t devId = static_cast<uint16_t>(headerWord & 0xFFFFu);
            const uint32_t clNum = (headerWord >> 16) & 0x3u;
            const uint8_t seq = static_cast<uint8_t>((headerWord >> 18) & 0xFFu);
            const uint32_t blen = std::min<uint32_t>(headerWord >> 26, static_cast<uint32_t>(payloadLen));
            if (host_.clients[clNum].devId == devId && blen <= 128) {
                host_.clients[clNum].ttlFrames = 0;
                const uint32_t w0 = (blen >= 4 && payload) ? readLe32(payload) : 0u;
                const uint32_t w1 = (blen >= 8 && payload) ? readLe32(payload + 4) : 0u;
                const PacketKind pk = classifyPacket(false, blen, w0, w1);
                if (pk == PacketKind::Txn) {
                    enterLockstep("ClientSend Txn received in onNetReceive");
                }
                const bool isUni = isClientUniRoomPacket(blen, w0, w1);
                static bool s_lastClientPktWasUni = true;
                bool logAudit = false;
                if (!isUni) {
                    logAudit = true;
                    s_lastClientPktWasUni = false;
                } else if (!s_lastClientPktWasUni) {
                    logAudit = true;
                    s_lastClientPktWasUni = true;
                }
                if (logAudit) {
                    char hexBuf[512];
                    int pos = 0;
                    const size_t wordCount = std::min<size_t>((blen + 3) / 4, 20);
                    for (size_t i = 0; i < wordCount && pos < 480; ++i) {
                        uint32_t wVal = 0;
                        for (size_t b = 0; b < 4 && (i * 4 + b) < blen; ++b) {
                            wVal |= (static_cast<uint32_t>(payload[i * 4 + b]) << (b * 8));
                        }
                        pos += snprintf(hexBuf + pos, sizeof(hexBuf) - pos, " w%zu=%08X", i, wVal);
                    }
                    RFU_LOG("[PKT-AUDIT-CS] cl=%u seq=%u len=%u pk=%d isUni=%d%s", clNum, seq, blen, static_cast<int>(pk), isUni ? 1 : 0, hexBuf);
                }
                uint32_t sup = 0;
                if (diag_.rtxLog.check(nowNs(), sup)) {
                    RFU_LOG("[RFU-CLASSIFY-CS] cl=%u len=%u w0=%08X w1=%08X pk=%d isUni=%d q=%zu sup=%u",
                            clNum, blen, w0, w1, static_cast<int>(pk), isUni ? 1 : 0, host_.clients[clNum].rx.count, sup);
                }
                const size_t maxCap = isUni ? kUniMaxRxQueue : kMaxPktQueue;
                const bool dropOldest = isUni;
                const int res = acceptOrderedPacket(
                    host_.clients[clNum].rx, host_.clients[clNum].lastClientSeq, 255u,
                    seq, payload, static_cast<uint16_t>(blen),
                    maxCap, dropOldest, diag_.uniCoalesced);
                const uint64_t rxPushNs = (res == 1) ? nowNs() : 0;
                diag_.maxQ = std::max(diag_.maxQ, diagQueueDepth());
                if (res >= 0) {
                    if (sendFn_) {
                        const uint8_t ackSeq = host_.clients[clNum].lastClientSeq;
                        const uint32_t ackHdr =
                            (static_cast<uint32_t>(ackSeq) << 18) |
                            (clNum << 16) |
                            devId;
                        sendFn_(senderSlot, NetType::HostAck, ackHdr, nullptr, 0);
                    }
                    const uint32_t w0 = (blen >= 4 && payload) ? readLe32(payload) : 0u;
                    const uint32_t w1 = (blen >= 8 && payload) ? readLe32(payload + 4) : 0u;
                    if (res == 1) {
                        diag_.rxData++;
                        RfuTraceRecord rec{};
                        rec.timestampNs = rxPushNs;
                        rec.frameNum = diagFrame();
                        rec.tpSeq = tpSeq;
                        rec.rfuSeq = seq;
                        rec.payloadLen = static_cast<uint16_t>(blen);
                        rec.deviceRole = 1; // Host
                        rec.packetType = static_cast<uint8_t>(NetType::ClientSend);
                        rec.eventStage = 8; // STAGE 8: HOST_RX_PUSH
                        rec.clNum = static_cast<uint8_t>(clNum);
                        traceRing_.push(rec);
                        if (!isUni && blen > 0) {
                            host_.clients[clNum].lastRxWasUni = false;
                            markNonUniActivity();
                            resetUniSteadyState("host_rx_non_uni", w0);
                        } else if (isUni) {
                            host_.clients[clNum].lastRxWasUni = true;
                            onIdlePacketSeen();
                        }
                        wakeWaiter = true;
                        if (diagShouldTrace(diagQueueDepth() > 1)) {
                            RFU_LOG("XCHG RX_DATA ClientSend f=%u cl=%u seq=%u last=%u len=%u w0=%08X w1=%08X q=%u com=%d",
                                    diagFrame(), clNum, seq, host_.clients[clNum].lastClientSeq, blen,
                                    w0, w1, diagQueueDepth(), static_cast<int>(comState_));
                        }
                        if (active_ && comState_ == ComState::WaitEvent) {
                            waitEventHoldoffCycles_ = 0;
                            scheduleTick(16);
                        }
                    } else if (res == 0) {
                        diag_.rxOoo++;
                        if (!isUni && blen > 0) {
                            host_.clients[clNum].lastRxWasUni = false;
                            markNonUniActivity();
                            resetUniSteadyState("host_rx_ooo_non_uni", w0);
                        }
                        uint32_t sup = 0;
                        if (diag_.oooLog.check(nowNs(), sup)) {
                            RFU_LOG("XCHG RX_OOO ClientSend f=%u cl=%u seq=%u last=%u len=%u q=%u sup=%u",
                                    diagFrame(), clNum, seq, host_.clients[clNum].lastClientSeq, blen,
                                    diagQueueDepth(), sup);
                        }
                    } else {
                        diag_.rxDup++;
                        uint32_t sup = 0;
                        if (diag_.dupLog.check(nowNs(), sup)) {
                            RFU_LOG("XCHG RX_DUP ClientSend f=%u cl=%u seq=%u last=%u len=%u q=%u sup=%u",
                                    diagFrame(), clNum, seq, host_.clients[clNum].lastClientSeq, blen,
                                    diagQueueDepth(), sup);
                        }
                    }
                } else {
                    diag_.qDrops++;
                    RFU_LOG("HOST PKT QUEUE FULL f=%u cl=%u seq=%02X lastSeq=%02X",
                            diagFrame(), clNum, seq, host_.clients[clNum].lastClientSeq);
                }
            }
        }
        break;

    case NetType::ClientAck:
        if (linkState_ == LinkState::Host) {
            const uint16_t devId = static_cast<uint16_t>(headerWord & 0xFFFFu);
            const uint32_t clNum = (headerWord >> 16) & 0x3u;
            const uint16_t ackSeq = static_cast<uint16_t>((headerWord >> 18) & 0x3FFFu);
            if (host_.clients[clNum].devId == devId) {
                host_.clients[clNum].ttlFrames = 0;
                const uint8_t clearBit = static_cast<uint8_t>(~(1u << clNum));
                const uint64_t now = nowNs();
                bool ackedAny = false;
                uint32_t lastAckUs = 0;
                uint8_t matchedRtx = 0;
                for (auto& entry : host_.txQueue) {
                    if (!entry.active || (entry.pendingSlots & (1u << clNum)) == 0) continue;
                    const bool matches = (ackSeq == 0) ||
                                         (entry.seq == ackSeq) ||
                                         isNewerSeq(ackSeq, entry.seq, 16383u);
                    if (matches) {
                        if (ackSeq != 0 && entry.seq == ackSeq && entry.firstSentNs > 0 && now >= entry.firstSentNs) {
                            const uint32_t sampleUs = static_cast<uint32_t>((now - entry.firstSentNs) / 1000ULL);
                            lastAckUs = sampleUs;
                            matchedRtx = entry.rtxCount;
                            diag_.ackTotalUs += sampleUs;
                            diag_.ackMaxUs = std::max<uint64_t>(diag_.ackMaxUs, sampleUs);
                            diag_.ackSamples++;
                            if (entry.rtxCount == 0) {
                                if (host_.srttUs == 0) {
                                    host_.srttUs = sampleUs;
                                    host_.rttvarUs = sampleUs / 2u;
                                } else {
                                    const uint32_t errUs = (sampleUs > host_.srttUs)
                                        ? (sampleUs - host_.srttUs)
                                        : (host_.srttUs - sampleUs);
                                    host_.rttvarUs = (host_.rttvarUs * 3u + errUs) / 4u;
                                    host_.srttUs = (host_.srttUs * 7u + sampleUs) / 8u;
                                }
                            }
                        }
                        entry.pendingSlots &= clearBit;
                        if (entry.pendingSlots == 0) {
                            entry.active = false;
                        }
                        ackedAny = true;
                    }
                }
                if (ackedAny) {
                    diag_.rxAck++;
                    if (active_ && comState_ == ComState::WaitEvent && hostPendingCount() <= kHostMaxPending) {
                        wakeWaiter = true;
                        waitEventHoldoffCycles_ = 0;
                        scheduleTick(16);
                    }
                    if (diagShouldTrace(lastAckUs > 250000u || matchedRtx > 0)) {
                        RFU_LOG("XCHG RX_ACK ClientAck f=%u ackSeq=%u txSeq=%u txPend=%u ackMs=%.2f rtx=%u srttMs=%.1f",
                                diagFrame(), ackSeq, host_.txSeq, hostPendingCount(),
                                static_cast<double>(lastAckUs) / 1000.0, matchedRtx,
                                static_cast<double>(host_.srttUs) / 1000.0);
                    }
                }
            }
        }
        break;

    case NetType::HostAck:
        if (linkState_ == LinkState::Client && senderSlot == client_.hostSlot) {
            const uint16_t devId = static_cast<uint16_t>(headerWord & 0xFFFFu);
            const uint32_t clNum = (headerWord >> 16) & 0x3u;
            const uint8_t ackSeq = static_cast<uint8_t>((headerWord >> 18) & 0xFFu);
            if (devId == client_.devId && clNum == client_.clNum) {
                const uint64_t now = nowNs();
                bool ackedAny = false;
                uint32_t lastAckUs = 0;
                uint8_t matchedRtx = 0;
                for (auto& entry : client_.txQueue) {
                    if (!entry.active) continue;
                    const bool matches = (ackSeq == 0) ||
                                         (entry.seq == ackSeq) ||
                                         isNewerSeq(ackSeq, entry.seq, 255u);
                    if (matches) {
                        if (ackSeq != 0 && entry.seq == ackSeq && entry.firstSentNs > 0 && now >= entry.firstSentNs) {
                            const uint32_t sampleUs = static_cast<uint32_t>((now - entry.firstSentNs) / 1000ULL);
                            lastAckUs = sampleUs;
                            matchedRtx = entry.rtxCount;
                            diag_.ackTotalUs += sampleUs;
                            diag_.ackMaxUs = std::max<uint64_t>(diag_.ackMaxUs, sampleUs);
                            diag_.ackSamples++;
                            if (entry.rtxCount == 0) {
                                if (client_.srttUs == 0) {
                                    client_.srttUs = sampleUs;
                                    client_.rttvarUs = sampleUs / 2u;
                                } else {
                                    const uint32_t errUs = (sampleUs > client_.srttUs)
                                        ? (sampleUs - client_.srttUs)
                                        : (client_.srttUs - sampleUs);
                                    client_.rttvarUs = (client_.rttvarUs * 3u + errUs) / 4u;
                                    client_.srttUs = (client_.srttUs * 7u + sampleUs) / 8u;
                                }
                            }
                        }
                        entry.active = false;
                        ackedAny = true;
                    }
                }
                if (ackedAny) {
                    diag_.rxAck++;
                    if (active_ && comState_ == ComState::WaitEvent && !clientWindowFull()) {
                        wakeWaiter = true;
                        scheduleTick(waitEventHoldoffCycles_ > 0
                                         ? static_cast<int32_t>(waitEventHoldoffCycles_)
                                         : 16);
                    }
                    if (diagShouldTrace(lastAckUs > 250000u || matchedRtx > 0)) {
                        RFU_LOG("XCHG RX_ACK HostAck f=%u ackSeq=%u txSeq=%u txPend=%u ackMs=%.2f rtx=%u srttMs=%.1f",
                                diagFrame(), ackSeq, client_.txSeq, clientPendingCount(),
                                static_cast<double>(lastAckUs) / 1000.0, matchedRtx,
                                static_cast<double>(client_.srttUs) / 1000.0);
                    }
                }
            }
        }
        break;

    case NetType::Ping:
        if (sendFn_) {
            sendFn_(senderSlot, NetType::Pong, headerWord, nullptr, 0);
        }
        break;

    case NetType::Pong: {
        const uint16_t seq = static_cast<uint16_t>(headerWord >> 16);
        onPeerPong(senderSlot, seq, 0, 0, nowNs(), diagFrame());
        break;
    }
    }
    return wakeWaiter;
}
