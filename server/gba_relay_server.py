#!/usr/bin/env python3
"""PocketLinkGBA UDP room relay. Run with: python server/gba_relay_server.py

Wire packets are binary and opaque transfer payloads are forwarded unchanged:
  JOIN:  b"PLG1J" + room[6] + peer[16]
  ACK:   b"PLG1A" + room[6] + peer[16] + slot[1] + players[1]
  DATA:  b"PLG1D" + room[6] + peer[16] + sequence[4] + payload
  RELAY: b"PLG1D" + room[6] + peer[16] + slot[1] + players[1] + sequence[4] + payload
  LIST:  b"PLG1S" -> Reply: b"PLG1R" + count[1] + (room[6] + players[1])*count
The relay supports up to four peers per six-character room code. It does not
synchronize emulator frames or inspect the SIO payload.
"""
from __future__ import annotations

import argparse
import socket
import time
from dataclasses import dataclass, field

MAGIC = b"PLG1"
ROOM_BYTES = 6
PEER_BYTES = 16
JOIN_LENGTH = 5 + ROOM_BYTES + PEER_BYTES
DATA_HEADER_LENGTH = 5 + ROOM_BYTES + PEER_BYTES + 4
MAX_PLAYERS = 4
PEER_TTL_SECONDS = 90.0


@dataclass
class Peer:
    address: tuple[str, int]
    slot: int
    last_seen: float


@dataclass
class Room:
    peers: dict[bytes, Peer] = field(default_factory=dict)


def valid_code(code: bytes) -> bool:
    return len(code) == ROOM_BYTES and all(
        ord("A") <= char <= ord("Z") or ord("0") <= char <= ord("9")
        for char in code
    )


def serve(bind: str, port: int) -> None:
    rooms: dict[bytes, Room] = {}
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind((bind, port))
    print(f"PocketLinkGBA relay listening on {bind}:{port}", flush=True)

    while True:
        packet, address = sock.recvfrom(65535)
        now = time.monotonic()
        if len(packet) < 5 or packet[:4] != MAGIC:
            continue

        if packet == MAGIC + b"S":
            for stale_code, room in list(rooms.items()):
                for stale_id, peer in list(room.peers.items()):
                    if now - peer.last_seen > PEER_TTL_SECONDS:
                        del room.peers[stale_id]
                if not room.peers:
                    del rooms[stale_code]
            active_rooms = [(code, len(r.peers)) for code, r in rooms.items() if r.peers]
            reply = MAGIC + b"R" + bytes([len(active_rooms)])
            for code, players in active_rooms:
                reply += code + bytes([players])
            sock.sendto(reply, address)
            continue

        if len(packet) < JOIN_LENGTH:
            continue

        kind = packet[4:5]
        room_code = packet[5:11]
        peer_id = packet[11:27]
        if not valid_code(room_code) or len(peer_id) != PEER_BYTES:
            continue

        if kind == b"J" and len(packet) == JOIN_LENGTH:
            room = rooms.setdefault(room_code, Room())
            for stale_id, peer in list(room.peers.items()):
                if now - peer.last_seen > PEER_TTL_SECONDS:
                    del room.peers[stale_id]
            if peer_id not in room.peers and len(room.peers) >= MAX_PLAYERS:
                sock.sendto(MAGIC + b"F" + room_code, address)
                continue
            peer = room.peers.get(peer_id)
            if peer is None:
                used = {entry.slot for entry in room.peers.values()}
                slot = next((value for value in range(MAX_PLAYERS) if value not in used), -1)
                if slot < 0:
                    sock.sendto(MAGIC + b"F" + room_code, address)
                    continue
                peer = Peer(address, slot, now)
                room.peers[peer_id] = peer
            else:
                peer.address = address
                peer.last_seen = now
            players = len(room.peers)
            ack = MAGIC + b"A" + room_code + peer_id + bytes((peer.slot, players))
            sock.sendto(ack, address)
            continue

        if kind == b"L" and len(packet) == JOIN_LENGTH:
            room = rooms.get(room_code)
            if room and peer_id in room.peers and room.peers[peer_id].address == address:
                del room.peers[peer_id]
                if not room.peers:
                    del rooms[room_code]
            continue

        if kind != b"D" or len(packet) < DATA_HEADER_LENGTH:
            continue
        room = rooms.get(room_code)
        peer = room.peers.get(peer_id) if room else None
        if peer is None or peer.address != address:
            continue

        peer.last_seen = now
        players = len(room.peers)
        sequence = packet[27:31]
        payload = packet[31:]
        relay_packet = (
            MAGIC + b"D" + room_code + peer_id +
            bytes((peer.slot, players)) + sequence + payload
        )
        for other_id, other in list(room.peers.items()):
            if other_id == peer_id:
                continue
            if now - other.last_seen > PEER_TTL_SECONDS:
                del room.peers[other_id]
                continue
            sock.sendto(relay_packet, other.address)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bind", default="0.0.0.0", help="UDP interface to bind (default: all)")
    parser.add_argument("--port", type=int, default=42070, help="UDP port (default: 42070)")
    args = parser.parse_args()
    serve(args.bind, args.port)


if __name__ == "__main__":
    main()
