package com.khais42x.pocketlink.omni.ui

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.charset.StandardCharsets

data class GbaRoom(val code: String, val players: Int)

object GbaRelayPollClient {
    private const val TAG = "GbaRelayPoll"

    suspend fun fetchRooms(host: String, port: Int): List<GbaRoom> = withContext(Dispatchers.IO) {
        val rooms = mutableListOf<GbaRoom>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = 1500
            }
            val address = InetAddress.getByName(host)
            val magicS = "PLG1".toByteArray(StandardCharsets.US_ASCII) + b("S")
            val sendPacket = DatagramPacket(magicS, magicS.size, address, port)
            socket.send(sendPacket)

            val buffer = ByteArray(1024)
            val receivePacket = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(receivePacket)
                val data = receivePacket.data
                val length = receivePacket.length
                // Expect "PLG1R" + count[1] + (room[6] + players[1])*count
                if (length >= 6 && data[0] == 'P'.code.toByte() && data[1] == 'L'.code.toByte() && data[2] == 'G'.code.toByte() && data[3] == '1'.code.toByte() && data[4] == 'R'.code.toByte()) {
                    val count = data[5].toInt() and 0xFF
                    var offset = 6
                    for (i in 0 until count) {
                        if (offset + 7 > length) break
                        val codeBytes = data.copyOfRange(offset, offset + 6)
                        val code = String(codeBytes, StandardCharsets.US_ASCII)
                        val players = data[offset + 6].toInt() and 0xFF
                        rooms.add(GbaRoom(code, players))
                        offset += 7
                    }
                }
            } catch (_: Exception) {
                // Timeout or receive error -> return empty list
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to poll GBA relay rooms", e)
        } finally {
            socket?.close()
        }
        rooms
    }

    private fun b(charStr: String): ByteArray = charStr.toByteArray(StandardCharsets.US_ASCII)
}
