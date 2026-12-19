#pragma once

#include <android/log.h>
#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <functional>

#include <mgba/core/timing.h>

struct GBASIO;

class RfuAdapter {
public:
    static constexpr uint32_t kNetMagic = 0x52465531u;  // "RFU1"
    static constexpr uint16_t kBroadcastDest = 0xFFFFu;
    static constexpr size_t kMaxPeers = 4;

    enum class NetType : uint32_t {
        Broadcast = 0,
        ConnectReq = 1,
        ConnectAck = 2,
        ConnectNack = 3,
        Disconnect = 4,
        HostSend = 5,
        ClientSend = 6,
        ClientAck = 7,
        HostAck = 8,
        Ping = 9,
        Pong = 10,
    };

    enum class RfuMode : uint8_t {
        Lockstep,   // Phase 4 transactions (Trade table, PC, 'A' talk menus). local_wait=OFF, uni_replay=OFF.
        Broadcast,  // Phases 1 & 2 (Lobby, Dialogue) and Phase 3 Movement. local_wait=ON, uni_replay=OFF.
        Steady      // Phase 3 Standing Idle only. local_wait=ON, uni_replay=ON (capped <= 3 frames).
    };

    enum class PacketKind : uint8_t {
        Lobby,
        RoomIdle,
        RoomMoving,
        Txn
    };

    struct RfuTraceRecord {
        uint64_t timestampNs = 0;
        uint32_t frameNum = 0;
        uint32_t tpSeq = 0;
        uint16_t rfuSeq = 0;
        uint16_t payloadLen = 0;
        uint8_t  deviceRole = 0; // 1 = Host, 2 = Client
        uint8_t  packetType = 0; // NetType (5=HostSend, 6=ClientSend, 7=ClientAck, 8=HostAck)
        uint8_t  eventStage = 0; // 1..9 stage ID
        uint8_t  clNum = 0;      // Client/slot index
    };

    class RfuTraceRing {
    private:
        static constexpr size_t kCapacity = 1024;
        std::array<RfuTraceRecord, kCapacity> ring_{};
        size_t head_{0};
        uint32_t overflowCount_{0};
        mutable std::mutex lock_;

    public:
        void push(const RfuTraceRecord& rec) {
            std::lock_guard<std::mutex> guard(lock_);
            if (head_ >= kCapacity && (head_ % kCapacity == 0)) {
                overflowCount_++;
            }
            ring_[head_ % kCapacity] = rec;
            head_++;
        }

        void dumpTrace(const char* reason) {
            std::array<RfuTraceRecord, kCapacity> snapshot{};
            size_t count = 0;
            uint32_t overflows = 0;
            {
                std::lock_guard<std::mutex> guard(lock_);
                if (head_ == 0) return;
                count = std::min(head_, kCapacity);
                const size_t start = (head_ > kCapacity) ? (head_ % kCapacity) : 0;
                overflows = overflowCount_;
                for (size_t i = 0; i < count; ++i) {
                    snapshot[i] = ring_[(start + i) % kCapacity];
                }
                head_ = 0;
                overflowCount_ = 0;
            } // Lock released HERE before any Logcat or I/O calls!

            __android_log_print(ANDROID_LOG_INFO, "aGBA-TRACE",
                                "=== RFU TRACE DUMP (%s) count=%zu overflow=%u ===",
                                reason, count, overflows);
            for (size_t i = 0; i < count; ++i) {
                const auto& r = snapshot[i];
                __android_log_print(ANDROID_LOG_INFO, "aGBA-TRACE",
                                    "T=%llu f=%u role=%d stg=%d tp=%u rfu=%u typ=%d len=%u cl=%d",
                                    static_cast<unsigned long long>(r.timestampNs), r.frameNum,
                                    r.deviceRole, r.eventStage, r.tpSeq, r.rfuSeq,
                                    r.packetType, r.payloadLen, r.clNum);
            }
        }
    };

    using SendFn = std::function<void(uint16_t destSlot, NetType type, uint32_t headerWord,
                                      const uint8_t* payload, size_t payloadSize)>;
    using PollFn = std::function<void()>;
    using PingTargetFn = std::function<void(int destSlot)>;
    using SharedClockFn = std::function<void(uint64_t& outMonoNs, int64_t& outSharedWallNs,
                                             double& outWallOffsetMs, uint32_t& outLastPeerFrame)>;

    RfuAdapter() = default;
    ~RfuAdapter();

    void attach(struct GBASIO* sio, struct mTiming* timing, int selfSlot,
                SendFn sendFn, PollFn pollFn);
    void setDiagnosticsCallbacks(PingTargetFn pingTargetFn, SharedClockFn sharedClockFn);
    void detach();
    void reset();
    void deactivate();
    void setSelfSlot(int slot) { selfSlot_ = slot; }

    bool isActive() const { return active_; }
    uint32_t currentFrame() const { return diagFrame(); }
    static PacketKind classifyPacket(bool fromHost, size_t len, uint32_t w0, uint32_t w1);

    mutable RfuTraceRing traceRing_{};

    uint16_t onWriteRCNT(uint16_t value);
    uint16_t onWriteSIOCNT(uint16_t value);
    uint32_t onTransfer32(uint32_t sentValue);

    bool onNetReceive(uint16_t senderSlot, NetType type, uint32_t headerWord,
                      const uint8_t* payload, size_t payloadLen, uint32_t tpSeq = 0);
    void onPeerPong(uint16_t senderSlot, uint16_t seq, uint64_t netRttUs,
                    uint32_t peerEchoUs, uint64_t netRxMonoNs, uint32_t peerFrame);
    void onPeerPingTimeout(uint16_t seq, uint32_t totalLoss);
    void pollNow();

private:
    enum class ComState {
        Reset = 0,
        Handshake = 1,
        WaitCmd = 2,
        WaitDat = 3,
        RespCmd = 4,
        RespDat = 5,
        RespErr = 6,
        RespErr2 = 7,
        WaitEvent = 8,
        WaitResp = 9,
    };

    enum class LinkState {
        Idle = 0,
        Host = 1,
        Connecting = 2,
        Client = 3,
    };

    static constexpr size_t kMaxPktQueue = 128;
    static constexpr size_t kUniMaxRxQueue = 3;
    static constexpr size_t kMaxOooQueue = 48;
    static constexpr size_t kMaxUnackedTx = 112;
    static constexpr int kMaxClientOutstanding = 24;
    static constexpr int kHostMaxPending = 32;
    static constexpr uint8_t kMaxRtxCount = 16;

    static constexpr int64_t kLockHoldUs      = 150000;         // 150ms lockstep hold window
    static constexpr int64_t kSteadyReentryUs = 500000;     // 500ms re-entry hold after leaving Steady
    static constexpr int kSteadyEnter     = 12;                 // 12 consecutive identical idle frames required
    static constexpr int kBcastToExit     = 4;                  // 4 consecutive broadcast packets to leave Lockstep
    static constexpr int kStableSame      = 2;                  // Consecutive identical packets required for stability
    static constexpr int kMaxReplayRun    = 3;                  // Maximum consecutive frames a packet can be replayed

    struct PeerReplayState {
        std::vector<uint8_t> lastRxData;
        size_t lastRxLen = 0;
        int sameCount = 0;
        int replayRun = 0;
        bool rxStable = false;

        void reset() {
            lastRxData.clear();
            lastRxLen = 0;
            sameCount = 0;
            replayRun = 0;
            rxStable = false;
        }
        void clear() { reset(); }
    };

    struct RxPacket {
        bool valid = false;
        bool idle = false;
        uint16_t seq = 0;
        uint16_t len = 0;
        std::array<uint8_t, 128> data{};
    };

    struct RxQueue {
        std::array<RxPacket, kMaxPktQueue> ring{};
        size_t head = 0;
        size_t count = 0;
        std::array<RxPacket, kMaxOooQueue> ooo{};

        void clear() {
            head = 0;
            count = 0;
            for (auto& p : ring) { p.valid = false; p.idle = false; }
            for (auto& p : ooo) { p.valid = false; p.idle = false; }
        }
        bool empty() const { return count == 0; }
        bool full() const { return count >= kMaxPktQueue; }
        const RxPacket* front() const { return count > 0 ? &ring[head] : nullptr; }
        const RxPacket* peek(size_t offset) const {
            return offset < count ? &ring[(head + offset) % kMaxPktQueue] : nullptr;
        }
        bool push(uint16_t seq, const uint8_t* payload, uint16_t len, bool idle = false) {
            if (count >= kMaxPktQueue) return false;
            const size_t tail = (head + count) % kMaxPktQueue;
            auto& dst = ring[tail];
            dst.valid = true;
            dst.idle = idle;
            dst.seq = seq;
            dst.len = len;
            if (len > 0 && payload) {
                std::memcpy(dst.data.data(), payload, len);
            }
            count++;
            return true;
        }
        bool removeOldestIdle() {
            for (size_t i = 0; i < count; ++i) {
                const size_t idx = (head + i) % kMaxPktQueue;
                if (!ring[idx].idle) continue;
                if (i == 0) {
                    pop();
                    return true;
                }
                for (size_t j = i; j < count - 1; ++j) {
                    const size_t cur = (head + j) % kMaxPktQueue;
                    const size_t next = (head + j + 1) % kMaxPktQueue;
                    ring[cur] = ring[next];
                }
                const size_t last = (head + count - 1) % kMaxPktQueue;
                ring[last].valid = false;
                ring[last].idle = false;
                count--;
                return true;
            }
            return false;
        }
        bool pushBounded(uint16_t seq, const uint8_t* payload, uint16_t len,
                         size_t maxCap, bool dropOldest, uint32_t& droppedOldestCount) {
            if (count >= maxCap) {
                if (!dropOldest) return false;
                while (count >= maxCap && removeOldestIdle()) {
                    droppedOldestCount++;
                }
            }
            return push(seq, payload, len, dropOldest);
        }
        bool hasNonLenPacket(uint16_t expectedLen) const {
            for (size_t i = 0; i < count; ++i) {
                const auto& p = ring[(head + i) % kMaxPktQueue];
                if (p.valid && p.len != expectedLen) return true;
            }
            for (const auto& o : ooo) {
                if (o.valid && o.len != expectedLen) return true;
            }
            return false;
        }
        void pop() {
            if (count == 0) return;
            ring[head].valid = false;
            head = (head + 1) % kMaxPktQueue;
            count--;
        }
    };

    struct TxEntry {
        bool active = false;
        uint16_t seq = 0;
        uint8_t byteLen = 0;
        uint8_t pendingSlots = 0;
        uint8_t rtxCount = 0;
        uint32_t ageCycles = 0;
        uint64_t firstSentNs = 0;
        std::array<uint32_t, 32> words{};
    };

    struct HostClientSlot {
        uint16_t peerSlot = 0;
        uint16_t devId = 0;
        uint16_t ttlFrames = 0;
        uint8_t lastClientSeq = 0;
        bool hasLastValidUniRx = false;
        bool lastRxWasUni = false;
        uint16_t lastValidUniLen = 0;
        std::array<uint8_t, 128> lastValidUniRx{};
        PeerReplayState replayState{};
        RxQueue rx{};
    };

    struct HostState {
        uint16_t devId = 0;
        uint8_t txTtl = 0;
        uint16_t txSeq = 0;
        uint32_t srttUs = 0;
        uint32_t rttvarUs = 0;
        std::array<TxEntry, kMaxUnackedTx> txQueue{};
        std::array<uint32_t, 6> bdata{};
        std::array<HostClientSlot, 4> clients{};
    };

    struct ClientState {
        uint16_t devId = 0;
        uint16_t clNum = 0;
        uint16_t hostSlot = 0;
        uint16_t lastHostSeq = 0;
        uint8_t txSeq = 0;
        uint32_t srttUs = 0;
        uint32_t rttvarUs = 0;
        bool hasLastValidUniRx = false;
        bool lastRxWasUni = false;
        uint16_t lastValidUniLen = 0;
        std::array<uint8_t, 128> lastValidUniRx{};
        PeerReplayState replayState{};
        std::array<TxEntry, kMaxUnackedTx> txQueue{};
        RxQueue rx{};
    };

    struct PeerBroadcast {
        bool valid = false;
        uint8_t ttl = 0;
        uint16_t deviceId = 0;
        std::array<uint32_t, 6> data{};
    };

    static void onTickEvent(struct mTiming* timing, void* context, uint32_t cyclesLate);
    void tick(uint32_t cycles);
    void scheduleTick(int32_t cycles);
    void frameUpdate();
    void processWaitState(uint32_t cycles);
    void processRetransmits(uint32_t cycles);
    void sendBroadcast();
    void sendDataPayload(uint16_t destSlot, NetType type, uint32_t headerWord,
                         const uint32_t* words, size_t byteLen);
    void enqueueHostTx(uint16_t seq, uint8_t byteLen, uint8_t mask, const std::array<uint32_t, 32>& words);
    void enqueueClientTx(uint8_t seq, uint8_t byteLen, const std::array<uint32_t, 32>& words);
    void clearHostClientTxMask(uint32_t clNum);
    uint32_t hostPendingCount() const;
    uint32_t clientPendingCount() const;
    static uint32_t currentRtoCycles(uint32_t srttUs, uint32_t rttvarUs);

    int32_t processCommand();
    bool hasDataAvailable() const;
    uint16_t nextDevId();
    uint32_t diagFrame() const;
    uint32_t diagCycles() const;
    uint32_t diagQueueDepth() const;
    void diagMaybeLogSummary();
    void updatePingTarget();
    void resetUniSteadyState(const char* reason, uint32_t nonIdleW0 = 0u);
    int64_t getNowUs() const;
    void updatePeerReplay(PeerReplayState& state, const uint8_t* data, size_t len, PacketKind kind);
    void clearAllReplayStates();
    bool canReplay(const PeerReplayState& state) const;
    void tickUniFrame();
    void enterLockstep(const char* reason = nullptr);
    void enterBroadcast(const char* reason = nullptr);
    void enterSteady(const char* reason = nullptr);
    bool checkAllPeersStable() const;
    bool canLocalWait() const;
    bool canLocalCmd27() const;
    void updateSteadyUniState();
    void onIdlePacketSeen();
    void logStateTrans(const char* event, uint32_t a = 0, uint32_t b = 0);
    void setLinkState(LinkState next, const char* reason);
    bool diagShouldTrace(bool isSpike);
    void refreshRuntimeFlags(bool force = false);
    void markNonUniActivity();
    bool hasNonUniQuietWindow(uint32_t minQuietFrames) const;
    bool clientWindowFull() const;

    struct RateLimitedLog {
        uint64_t lastLogNs = 0;
        uint32_t suppressed = 0;

        bool check(uint64_t nowNs, uint32_t& outSuppressed) {
            if (lastLogNs == 0 || (nowNs - lastLogNs) >= 200000000ULL) {
                outSuppressed = suppressed;
                suppressed = 0;
                lastLogNs = nowNs;
                return true;
            }
            suppressed++;
            return false;
        }
    };

    struct DiagStats {
        uint32_t detailBudget = 120;
        uint32_t xchgCounter = 0;
        uint32_t cmd24 = 0;
        uint32_t cmd25 = 0;
        uint32_t cmd26 = 0;
        uint32_t cmd27 = 0;
        uint32_t cmd37 = 0;
        uint32_t waitResp = 0;
        uint32_t waitLocal = 0;
        uint32_t uniReplay = 0;
        uint32_t uniCoalesced = 0;
        uint32_t rtxCount = 0;
        uint32_t rxData = 0;
        uint32_t rxAck = 0;
        uint32_t rxDup = 0;
        uint32_t rxOoo = 0;
        uint32_t qDrops = 0;
        uint32_t maxQ = 0;
        uint32_t waitStartFrame = 0;
        uint64_t waitStartNs = 0;
        uint64_t waitTotalUs = 0;
        uint64_t waitMaxUs = 0;
        uint32_t waitSamples = 0;
        uint64_t ackTotalUs = 0;
        uint64_t ackMaxUs = 0;
        uint32_t ackSamples = 0;
        uint64_t peerPingTotalUs = 0;
        uint64_t peerPingMaxUs = 0;
        uint32_t peerPingSamples = 0;
        uint32_t peerPingLoss = 0;
        uint64_t lastSummaryNs = 0;
        RateLimitedLog oooLog{};
        RateLimitedLog dupLog{};
        RateLimitedLog rtxLog{};
    };

    struct GBASIO* sio_ = nullptr;
    struct mTiming* timing_ = nullptr;
    struct mTimingEvent tickEvent_{};
    bool eventScheduled_ = false;
    uint32_t lastTickTime_ = 0;
    uint32_t frameCycleAccum_ = 0;

    int selfSlot_ = 0;
    SendFn sendFn_;
    PollFn pollFn_;
    PingTargetFn pingTargetFn_;
    SharedClockFn sharedClockFn_;

    bool active_ = false;
    bool inProcessWait_ = false;
    uint16_t prevRcnt_ = 0x8000;
    uint16_t prevSiocnt_ = 0;

    ComState comState_ = ComState::Reset;
    LinkState linkState_ = LinkState::Idle;

    uint32_t prevData_ = 0;
    uint32_t cnt_ = 0;
    uint8_t cmd_ = 0;
    uint32_t plen_ = 0;
    std::array<uint32_t, 256> buf_{};

    uint8_t timeoutFrames_ = 32;
    uint8_t rtxMax_ = 4;
    uint32_t timeoutCycles_ = 0;
    uint32_t respTimeoutCycles_ = 0;
    uint32_t waitEventHoldoffCycles_ = 0;

    static constexpr uint32_t STEADY_UNI_ENTER_THRESHOLD = 12;
    RfuMode rfuMode_ = RfuMode::Broadcast;
    int64_t lockstepUntilUs_ = 0;
    int64_t steadyReentryHoldUs_ = 0;
    int bcastStreak_ = 0;
    int idleStreak_ = 0;
    bool selfIdleThisFrame_ = false;
    bool sawNonIdleThisFrame_ = false;
    bool steadyUniActive_ = false;
    bool steadyUniSent_ = false;
    bool steadyUniRecv_ = false;
    uint32_t steadyUniStreak_ = 0;
    uint32_t negotiationLockout_ = 0;
    uint32_t tradeLogFrame_ = 0;
    bool waitCompletedLocally_ = false;
    uint8_t lastWaitCmd_ = 0;
    uint32_t lastUniFrame_ = 0xFFFFFFFFu;
    uint32_t clientJitterHoldFrames_ = 0;
    bool hasNonUniFrame_ = false;
    uint32_t lastNonUniFrame_ = 0;
    bool flagLocalWait_ = false;
    bool flagLocalCmd27_ = false;
    bool flagUniReplay_ = false;
    bool flagUniSubframeHoldoff_ = false;
    uint64_t lastFlagRefreshNs_ = 0;
    bool loggedInitialFlags_ = false;
    int lastNotifiedPingTarget_ = -1;
    uint32_t lastPeerPongFrame_ = 0;
    uint32_t cmd24BurstCount_ = 0;
    uint32_t cmd24BurstStartFrame_ = 0;
    uint32_t cmd25BurstCount_ = 0;
    uint32_t cmd25BurstStartFrame_ = 0;
    bool loggedCmd24Keepalive_ = false;
    bool loggedCmd24Ni_ = false;
    bool loggedCmd25Ni_ = false;

    struct {
        std::array<uint32_t, 32> buf{};
        uint8_t byteLen = 0;
    } txBuf_{};

    HostState host_{};
    ClientState client_{};
    std::array<PeerBroadcast, kMaxPeers> peerBcst_{};
    uint16_t devIdSeq_ = 1;
    uint16_t connectingSlot_ = 0;
    uint16_t connectingReqId_ = 0;
    uint32_t connectingPolls_ = 0;
    uint32_t lastHostAcceptLog_ = 0xFFFFFFFFu;
    uint32_t lastRecvLog_ = 0xFFFFFFFFu;
    uint32_t lastSendLog_ = 0xFFFFFFFFu;
    DiagStats diag_{};
};
