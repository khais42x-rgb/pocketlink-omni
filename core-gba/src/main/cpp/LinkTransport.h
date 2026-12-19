#pragma once

#include <array>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstdint>
#include <deque>
#include <mutex>
#include <string>
#include <thread>
#include <utility>
#include <vector>
#include <netinet/in.h>

#include <mgba/gba/interface.h>

#include "RfuAdapter.h"

class LinkTransport {
public:
    LinkTransport(std::string host, int port, std::string room);
    ~LinkTransport();
    struct GBASIODriver* driver();
    void poll();
    void setFastForward(bool enabled);
    bool isRfuActive() const { return rfu_.isActive(); }
    int socketFd() const { return socket_; }
    int wakeFd() const {
        return (wakePipeBroken_.load(std::memory_order_relaxed) ? -1 : emuWakePipe_[0]);
    }
    void markWakePipeBroken() {
        wakePipeBroken_.store(true, std::memory_order_release);
    }

private:
    struct QueuedRfuPacket {
        uint16_t senderSlot = 0;
        RfuAdapter::NetType type = RfuAdapter::NetType::Broadcast;
        uint32_t headerWord = 0;
        std::array<uint8_t, 128> payload{};
        size_t payloadLen = 0;
        uint64_t rxMonoNs = 0;
        uint32_t tpSeq = 0;
        bool isPong = false;
        uint16_t pongSeq = 0;
        uint64_t pongNetRttUs = 0;
        uint32_t peerEchoUs = 0;
        uint32_t pongPeerFrame = 0;
    };

    struct QueuedLegacyPacket {
        int remoteSlot = 0;
        uint32_t sequence = 0;
        uint8_t mode = 0;
        std::vector<uint8_t> payload;
    };

    static LinkTransport& from(struct GBASIODriver*);
    static bool init(struct GBASIODriver*);
    static void deinit(struct GBASIODriver*);
    static void reset(struct GBASIODriver*);
    static void setMode(struct GBASIODriver*, enum GBASIOMode);
    static bool handlesMode(struct GBASIODriver*, enum GBASIOMode);
    static int connectedDevices(struct GBASIODriver*);
    static int deviceId(struct GBASIODriver*);
    static uint16_t writeSIOCNT(struct GBASIODriver*, uint16_t);
    static uint16_t writeRCNT(struct GBASIODriver*, uint16_t);
    static bool start(struct GBASIODriver*);
    static void finishMultiplayer(struct GBASIODriver*, uint16_t data[4]);
    static uint8_t finishNormal8(struct GBASIODriver*);
    static uint32_t finishNormal32(struct GBASIODriver*);

    bool connect();
    void startNetThread();
    void stopNetThread();
    void netThreadLoop();
    void signalEmuWake();
    void drainEmuWakePipe();
    void processIncomingDatagram(const uint8_t* data, ssize_t size, uint64_t rxMonoNs,
                                 int64_t rxWallNs, bool allowDirectLegacy);
    void sendJoin();
    void sendLeave();
    void sendPeerPing(uint16_t destSlot);
    bool sendPacket(uint8_t mode, uint32_t sequence, const uint8_t* payload, size_t size);
    void sendRfuPacket(uint16_t destSlot, RfuAdapter::NetType type, uint32_t headerWord,
                       const uint8_t* payload, size_t payloadSize);
    void syncSioState();
    void pollRoom(bool allowDispatch);
    bool sendTransfer(uint8_t mode, const uint8_t* payload, size_t size,
                      std::vector<std::pair<int, std::vector<uint8_t>>>& received);
    void getSharedClockInfo(uint64_t& outMonoNs, int64_t& outSharedWallNs,
                            double& outWallOffsetMs, uint32_t& outLastPeerFrame) const;

    struct GBASIODriver driver_{};
    RfuAdapter rfu_{};
    std::string host_;
    std::string room_;
    std::string peer_;
    int port_;
    int socket_ = -1;
    sockaddr_storage serverAddress_{};
    socklen_t serverAddressLength_ = 0;
    bool addressResolved_ = false;

    std::atomic<bool> joined_{false};
    std::atomic<bool> peerActive_{false};
    std::atomic<bool> peerNormalSlave_{false};
    std::atomic<bool> fastForward_{false};
    std::atomic<bool> rfuActiveFlag_{false};
    std::atomic<int> slot_{0};
    std::atomic<int> players_{1};
    std::atomic<int> consecutiveTimeouts_{0};
    std::atomic<int> peerPingTargetSlot_{-1};
    std::atomic<uint32_t> emuFrame_{0};
    std::atomic<uint32_t> lastPeerFrame_{0};
    std::atomic<bool> wakePipeBroken_{false};

    bool hasLastMasterSeq_ = false;
    bool pollingRoom_ = false;
    uint32_t lastMasterSeq_ = 0;

    std::mutex txMutex_;
    uint32_t sequence_ = 0;
    uint64_t lastJoinAttemptMonoNs_ = 0;
    uint64_t lastJoinSentMonoNs_ = 0;
    bool joinAckPending_ = false;

    uint16_t peerPingSeq_ = 0;
    uint64_t peerPingSentMonoNs_ = 0;
    int64_t peerPingSentWallNs_ = 0;
    uint64_t lastPeerPingTxMonoNs_ = 0;
    bool peerPingWaiting_ = false;

    mutable std::mutex clockMutex_;
    bool hasWallOffset_ = false;
    int64_t wallOffsetNs_ = 0;
    uint64_t bestPingRttUs_ = UINT64_MAX;

    std::mutex rxMutex_;
    std::vector<QueuedRfuPacket> rfuRxQueue_;
    std::vector<QueuedRfuPacket> rfuDispatchScratch_;

    std::mutex legacyMutex_;
    std::condition_variable legacyCv_;
    std::deque<QueuedLegacyPacket> legacyRxQueue_;

    std::thread netThread_;
    std::atomic<bool> netStopRequested_{false};
    int netStopPipe_[2]{-1, -1};
    int emuWakePipe_[2]{-1, -1};

    std::mutex diagMutex_;
    struct Diag {
        uint32_t pollTrueCalls = 0;
        uint32_t pollFalseCalls = 0;
        uint32_t pollSkipped = 0;
        uint32_t pollNowCalls = 0;
        uint32_t recvDgrams = 0;
        uint32_t recvRfuDgrams = 0;
        uint32_t sendtoCalls = 0;
        uint32_t sendtoErrs = 0;
        uint32_t maxPollUs = 0;
        uint32_t maxRecvUs = 0;
        uint32_t maxSendtoUs = 0;
        uint32_t joinSent = 0;
        uint32_t joinAck = 0;
        uint32_t relayRttLastUs = 0;
        uint32_t relayRttMaxUs = 0;
        uint64_t relayRttTotalUs = 0;
        uint32_t relayRttSamples = 0;
        uint64_t qDelayTotalUs = 0;
        uint32_t qDelayMaxUs = 0;
        uint32_t qDelaySamples = 0;
        uint32_t peerPingTimeoutCount = 0;
        uint32_t peerPingTimeoutReported = 0;
        uint16_t lastPeerPingTimeoutSeq = 0;
        std::chrono::steady_clock::time_point lastStatTime{};
    } diag_{};
};
