#ifndef POCKETLINK_IR_BRIDGE_H
#define POCKETLINK_IR_BRIDGE_H

#include <cstdint>
#include <vector>
#include <mutex>
#include <deque>

namespace PocketLinkIR {

void init();
void reset();
void receiveIrData(const uint8_t* data, size_t length);
bool pollIrData(std::vector<uint8_t>& outData);

uint8_t processIrSpiByte(uint8_t command, uint8_t val, uint32_t pos);

} // namespace PocketLinkIR

#endif // POCKETLINK_IR_BRIDGE_H
