#pragma once

#include <cstdint>

#include <mgba/gba/interface.h>

#include "RfuAdapter.h"

class LocalLinkDriver {
public:
    LocalLinkDriver();
    struct GBASIODriver* driver(int slot);

private:
    struct Slot {
        struct GBASIODriver d{};
        LocalLinkDriver* owner = nullptr;
        int index = 0;
    };

    static Slot& from(struct GBASIODriver*);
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

    Slot slots_[2];
    RfuAdapter rfu_[2];
};
