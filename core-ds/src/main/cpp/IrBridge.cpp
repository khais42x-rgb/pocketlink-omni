#include "IrBridge.h"
#include <mutex>
#include <deque>
#include <vector>

namespace PocketLinkIR {

static std::mutex irMutex;
static std::deque<uint8_t> rxBuffer;
static std::vector<uint8_t> txBuffer;

void init() {
    std::lock_guard<std::mutex> lock(irMutex);
    rxBuffer.clear();
    txBuffer.clear();
}

void reset() {
    init();
}

void receiveIrData(const uint8_t* data, size_t length) {
    if (!data || length == 0) return;
    std::lock_guard<std::mutex> lock(irMutex);
    for (size_t i = 0; i < length; i++) {
        rxBuffer.push_back(data[i]);
    }
}

bool pollIrData(std::vector<uint8_t>& outData) {
    std::lock_guard<std::mutex> lock(irMutex);
    if (txBuffer.empty()) return false;
    outData = std::move(txBuffer);
    txBuffer.clear();
    return true;
}

uint8_t processIrSpiByte(uint8_t command, uint8_t val, uint32_t pos) {
    std::lock_guard<std::mutex> lock(irMutex);

    txBuffer.push_back(val);

    if (!rxBuffer.empty()) {
        uint8_t rxByte = rxBuffer.front();
        rxBuffer.pop_front();
        return rxByte;
    }

    if (command == 0x08) {
        return 0xAA;
    }

    return 0x00;
}

} // namespace PocketLinkIR
