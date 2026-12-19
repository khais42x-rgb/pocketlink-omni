#include "LocalLinkDriver.h"

#include <mgba/internal/gba/gba.h>
#include <mgba/internal/gba/io.h>
#include <mgba/internal/gba/sio.h>

LocalLinkDriver::LocalLinkDriver() {
    for (int i = 0; i < 2; ++i) {
        slots_[i].owner = this;
        slots_[i].index = i;
        slots_[i].d.init = init;
        slots_[i].d.deinit = deinit;
        slots_[i].d.reset = reset;
        slots_[i].d.setMode = setMode;
        slots_[i].d.handlesMode = handlesMode;
        slots_[i].d.connectedDevices = connectedDevices;
        slots_[i].d.deviceId = deviceId;
        slots_[i].d.writeSIOCNT = writeSIOCNT;
        slots_[i].d.writeRCNT = writeRCNT;
        slots_[i].d.start = start;
        slots_[i].d.finishMultiplayer = finishMultiplayer;
        slots_[i].d.finishNormal8 = finishNormal8;
        slots_[i].d.finishNormal32 = finishNormal32;
    }
}

struct GBASIODriver* LocalLinkDriver::driver(int slot) {
    return slot >= 0 && slot < 2 ? &slots_[slot].d : nullptr;
}

LocalLinkDriver::Slot& LocalLinkDriver::from(struct GBASIODriver* d) {
    return *reinterpret_cast<Slot*>(d);
}

bool LocalLinkDriver::init(struct GBASIODriver* d) {
    if (!d || !d->p || !d->p->p) {
        return true;
    }
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    const int selfIdx = slot.index;
    const int otherIdx = other.index;
    LocalLinkDriver* owner = slot.owner;
    owner->rfu_[selfIdx].attach(
        d->p,
        &d->p->p->timing,
        selfIdx,
        [owner, selfIdx, otherIdx](uint16_t destSlot, RfuAdapter::NetType type, uint32_t headerWord,
                                   const uint8_t* payload, size_t payloadSize) {
            if (!owner->slots_[otherIdx].d.p) return;
            if (destSlot == RfuAdapter::kBroadcastDest || destSlot == static_cast<uint16_t>(otherIdx)) {
                owner->rfu_[otherIdx].onNetReceive(
                    static_cast<uint16_t>(selfIdx), type, headerWord, payload, payloadSize);
            }
        },
        nullptr);
    return true;
}

void LocalLinkDriver::deinit(struct GBASIODriver* d) {
    if (d) {
        Slot& slot = from(d);
        slot.owner->rfu_[slot.index].detach();
        d->p = nullptr;
    }
}

void LocalLinkDriver::reset(struct GBASIODriver* d) {
    if (d) {
        Slot& slot = from(d);
        slot.owner->rfu_[slot.index].reset();
    }
}

void LocalLinkDriver::setMode(struct GBASIODriver* d, enum GBASIOMode mode) {
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    struct GBASIO* sio = d->p;
    struct GBASIO* otherSio = other.d.p;
    if (!sio) {
        return;
    }
    if (mode == GBA_SIO_MULTI) {
        slot.owner->rfu_[slot.index].deactivate();
    }
    if (mode == GBA_SIO_MULTI) {
        if (otherSio && otherSio->mode == GBA_SIO_MULTI) {
            sio->siocnt = GBASIOMultiplayerFillReady(sio->siocnt);
            sio->siocnt = GBASIOMultiplayerSetSlave(sio->siocnt, slot.index != 0);
            sio->siocnt = GBASIOMultiplayerSetId(sio->siocnt, slot.index);
            sio->rcnt = GBASIORegisterRCNTSetSi(sio->rcnt, slot.index != 0);

            otherSio->siocnt = GBASIOMultiplayerFillReady(otherSio->siocnt);
            otherSio->siocnt = GBASIOMultiplayerSetSlave(otherSio->siocnt, other.index != 0);
            otherSio->siocnt = GBASIOMultiplayerSetId(otherSio->siocnt, other.index);
            otherSio->rcnt = GBASIORegisterRCNTSetSi(otherSio->rcnt, other.index != 0);
        } else {
            sio->siocnt = GBASIOMultiplayerClearReady(sio->siocnt);
        }
    } else if (otherSio && otherSio->mode == GBA_SIO_MULTI) {
        otherSio->siocnt = GBASIOMultiplayerClearReady(otherSio->siocnt);
    }
}

bool LocalLinkDriver::handlesMode(struct GBASIODriver*, enum GBASIOMode mode) {
    return mode == GBA_SIO_MULTI || mode == GBA_SIO_NORMAL_8 || mode == GBA_SIO_NORMAL_32;
}

int LocalLinkDriver::connectedDevices(struct GBASIODriver* d) {
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    return other.d.p ? 1 : 0;
}

int LocalLinkDriver::deviceId(struct GBASIODriver* d) {
    return from(d).index;
}

uint16_t LocalLinkDriver::writeSIOCNT(struct GBASIODriver* d, uint16_t value) {
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    struct GBASIO* sio = d->p;
    struct GBASIO* otherSio = other.d.p;
    if (!sio) {
        return value;
    }
    switch (sio->mode) {
    case GBA_SIO_MULTI:
        if (otherSio && otherSio->mode == GBA_SIO_MULTI) {
            value = GBASIOMultiplayerFillReady(value);
            value = GBASIOMultiplayerSetSlave(value, slot.index != 0);
            value = GBASIOMultiplayerSetId(value, slot.index);
            sio->rcnt = GBASIORegisterRCNTSetSi(sio->rcnt, slot.index != 0);

            otherSio->siocnt = GBASIOMultiplayerFillReady(otherSio->siocnt);
            otherSio->siocnt = GBASIOMultiplayerSetSlave(otherSio->siocnt, other.index != 0);
            otherSio->siocnt = GBASIOMultiplayerSetId(otherSio->siocnt, other.index);
            otherSio->rcnt = GBASIORegisterRCNTSetSi(otherSio->rcnt, other.index != 0);
        } else {
            value = GBASIOMultiplayerClearReady(value);
        }
        break;
    case GBA_SIO_NORMAL_8:
    case GBA_SIO_NORMAL_32: {
        RfuAdapter& rfu = slot.owner->rfu_[slot.index];
        RfuAdapter& otherRfu = slot.owner->rfu_[other.index];
        if (sio->mode == GBA_SIO_NORMAL_32 && rfu.isActive()) {
            return rfu.onWriteSIOCNT(value);
        }
        // Link cable Normal mode requires one Sc=1 (master) and one Sc=0 (slave).
        const bool isMaster = GBASIONormalIsSc(value);
        const bool pairReady = !otherRfu.isActive() && otherSio && otherSio->mode == sio->mode &&
            isMaster != GBASIONormalIsSc(otherSio->siocnt);
        if (pairReady) {
            value = GBASIONormalClearSi(value);
            otherSio->siocnt = GBASIONormalClearSi(otherSio->siocnt);
        } else {
            value = GBASIONormalFillSi(value);
        }
        break;
    }
    default:
        break;
    }
    return value;
}

uint16_t LocalLinkDriver::writeRCNT(struct GBASIODriver* d, uint16_t value) {
    if (!d || !d->p) {
        return value;
    }
    Slot& slot = from(d);
    if (d->p->mode == GBA_SIO_GPIO) {
        return slot.owner->rfu_[slot.index].onWriteRCNT(value);
    }
    return value;
}

bool LocalLinkDriver::start(struct GBASIODriver* d) {
    Slot& slot = from(d);
    struct GBASIO* sio = d->p;
    if (!sio) {
        return false;
    }
    if (sio->mode == GBA_SIO_MULTI) {
        // Master (slot 0) drives transfer timing; Slave (slot 1) is completed atomically by Master.
        return slot.index == 0;
    }
    if (sio->mode == GBA_SIO_NORMAL_8 || sio->mode == GBA_SIO_NORMAL_32) {
        // Only the Sc=1 (internal clock) owner drives Normal transfers.
        return GBASIONormalIsSc(sio->siocnt);
    }
    return true;
}

void LocalLinkDriver::finishMultiplayer(struct GBASIODriver* d, uint16_t data[4]) {
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    struct GBASIO* sio0 = d->p;
    struct GBASIO* sio1 = other.d.p;
    struct GBA* gba0 = sio0 ? sio0->p : nullptr;
    struct GBA* gba1 = sio1 ? sio1->p : nullptr;

    const uint16_t local = gba0 ? gba0->memory.io[GBA_REG(SIOMLT_SEND)] : 0xFFFF;
    data[0] = 0xFFFF;
    data[1] = 0xFFFF;
    data[2] = 0xFFFF;
    data[3] = 0xFFFF;
    data[slot.index] = local;

    if (gba1 && sio1->mode == GBA_SIO_MULTI) {
        data[other.index] = gba1->memory.io[GBA_REG(SIOMLT_SEND)];
        mTimingDeschedule(&gba1->timing, &sio1->completeEvent);
        GBASIOMultiplayerFinishTransfer(sio1, data, 0);
    }
}

uint8_t LocalLinkDriver::finishNormal8(struct GBASIODriver* d) {
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    struct GBASIO* sio0 = d->p;
    struct GBASIO* sio1 = other.d.p;
    struct GBA* gba0 = sio0 ? sio0->p : nullptr;
    struct GBA* gba1 = sio1 ? sio1->p : nullptr;

    const uint8_t local = gba0 ? static_cast<uint8_t>(gba0->memory.io[GBA_REG(SIODATA8)]) : 0xFF;
    if (gba1 && sio1->mode == GBA_SIO_NORMAL_8 && GBASIONormalIsStart(sio1->siocnt) &&
        GBASIONormalIsSc(sio0->siocnt) != GBASIONormalIsSc(sio1->siocnt)) {
        const uint8_t remote = static_cast<uint8_t>(gba1->memory.io[GBA_REG(SIODATA8)]);
        mTimingDeschedule(&gba1->timing, &sio1->completeEvent);
        GBASIONormal8FinishTransfer(sio1, local, 0);
        return remote;
    }
    return 0xFF;
}

uint32_t LocalLinkDriver::finishNormal32(struct GBASIODriver* d) {
    Slot& slot = from(d);
    Slot& other = slot.owner->slots_[slot.index ^ 1];
    struct GBASIO* sio0 = d->p;
    struct GBASIO* sio1 = other.d.p;
    struct GBA* gba0 = sio0 ? sio0->p : nullptr;
    struct GBA* gba1 = sio1 ? sio1->p : nullptr;

    const uint32_t local = gba0
        ? static_cast<uint32_t>(gba0->memory.io[GBA_REG(SIODATA32_LO)]) |
          (static_cast<uint32_t>(gba0->memory.io[GBA_REG(SIODATA32_HI)]) << 16)
        : 0xFFFFFFFFu;
    RfuAdapter& rfu = slot.owner->rfu_[slot.index];
    RfuAdapter& otherRfu = slot.owner->rfu_[other.index];
    if (rfu.isActive() || (local & 0xFFFFu) == 0x494Eu) {
        return rfu.onTransfer32(local);
    }
    if (!otherRfu.isActive() && gba1 && sio1->mode == GBA_SIO_NORMAL_32 &&
        GBASIONormalIsStart(sio1->siocnt) &&
        GBASIONormalIsSc(sio0->siocnt) != GBASIONormalIsSc(sio1->siocnt)) {
        const uint32_t remote =
            static_cast<uint32_t>(gba1->memory.io[GBA_REG(SIODATA32_LO)]) |
            (static_cast<uint32_t>(gba1->memory.io[GBA_REG(SIODATA32_HI)]) << 16);
        mTimingDeschedule(&gba1->timing, &sio1->completeEvent);
        GBASIONormal32FinishTransfer(sio1, local, 0);
        return remote;
    }
    return 0xFFFFFFFFu;
}
