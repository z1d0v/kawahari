#!/usr/bin/env python3
"""
Kawahari desktop fake-dash simulator (mySPIN 2.0.9 TCP screen protocol).

Usage:
  python3 tools/fake-dash/fake_dash.py [--port 7195] [--save-latest /tmp/kawahari.jpg]

With an Android phone connected over USB:
  adb reverse tcp:7195 tcp:7195
Then tap "Connect Fake-Dash" to 127.0.0.1:7195 in Kawahari.

Keyboard controls (when GUI window is active):
  Up / Down  -> key codes 30 / 31 (Upper / Lower MODE)
  Return     -> key code 12 (Middle OK)
  Escape     -> key code 14 (RESET Back)
"""

import argparse
import io
import socket
import struct
import threading
import time

HEADER_FMT = "<BII"  # u8 type, u32 zero, u32 payload_len
HEADER_SIZE = 9

MSG_CLIENT_PROTOCOL_VERSION = 1
MSG_SERVER_PROTOCOL_ACK = 2
MSG_CLIENT_INIT = 11
MSG_SERVER_INIT_ACK = 12
MSG_SERVER_INIT = 14
MSG_CLIENT_INIT_DONE = 17
MSG_SERVER_INIT_DONE = 18
MSG_FRAMEBUFFER_UPDATE_REQUEST = 25
MSG_FRAMEBUFFER_UPDATE = 26
MSG_CLIENT_CUSTOM_DATA = 67
MSG_PING = 128
MSG_PING_ACK = 129


def build_client_init(width: int = 864, height: int = 320) -> bytes:
    name = b"ICC_6_5"
    buf = bytearray()
    buf += struct.pack("<BH", 1, len(name)) + name
    buf += struct.pack("<HHHH", width, height, 142, 52)
    buf += struct.pack("<I", 0x335)       # capabilities
    buf += struct.pack("<BBIB", 3, 2, 0, 0)  # ARGB8888, little-endian, no override, extra=0
    buf += struct.pack("<I", 1)           # JPEG supported
    buf += struct.pack("<B", 0)           # custom data count
    keys = bytes([12, 14, 30, 31])
    buf += struct.pack("<B", len(keys)) + keys
    buf += struct.pack("<HI", 0, 0)
    return bytes(buf)


def read_exact(sock: socket.socket, n: int) -> bytes:
    buf = bytearray()
    while len(buf) < n:
        chunk = sock.recv(n - len(buf))
        if not chunk:
            raise ConnectionError("peer closed")
        buf.extend(chunk)
    return bytes(buf)


def read_packet(sock: socket.socket):
    header = read_exact(sock, HEADER_SIZE)
    pkt_type, _zero, length = struct.unpack(HEADER_FMT, header)
    payload = read_exact(sock, length) if length else b""
    return pkt_type, payload


def send_packet(sock: socket.socket, lock: threading.Lock, pkt_type: int, payload: bytes = b""):
    header = struct.pack(HEADER_FMT, pkt_type, 0, len(payload))
    with lock:
        sock.sendall(header + payload)


def main():
    parser = argparse.ArgumentParser(description="Kawahari 864x320 fake-dash TCP receiver")
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=7195)
    parser.add_argument("--save-latest", default="", help="Optional path to overwrite with latest JPEG")
    parser.add_argument("--headless", action="store_true", help="Disable Tk preview window")
    args = parser.parse_args()

    latest_jpeg = {"data": None, "seq": 0}
    active_conn = {"sock": None, "lock": threading.Lock(), "key_sent_ns": 0}

    def send_key(key_code: int):
        sock = active_conn["sock"]
        if sock is None:
            return
        # mySPIN 2.0.9 ClientCustomData kind=5, action=1 (PRESS), len=1, u8 keyCode
        payload = struct.pack("<BHHB", 5, 1, 1, key_code)
        active_conn["key_sent_ns"] = time.monotonic_ns()
        try:
            send_packet(sock, active_conn["lock"], MSG_CLIENT_CUSTOM_DATA, payload)
            print(f"[key] sent code={key_code}")
        except OSError as exc:
            print(f"[key] send failed: {exc}")

    def handle_client(conn: socket.socket, addr):
        conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        active_conn["sock"] = conn
        lock = active_conn["lock"]
        print(f"[dash] phone connected from {addr}")

        frames = 0
        window_start = time.monotonic()
        try:
            # Wait for initial Ping(128) or start handshake directly
            pkt_type, _ = read_packet(conn)
            print(f"[dash] rx initial type={pkt_type}")
            send_packet(conn, lock, MSG_CLIENT_PROTOCOL_VERSION, struct.pack("<HHH", 2, 0, 9))

            while True:
                pkt_type, payload = read_packet(conn)
                if pkt_type == MSG_SERVER_PROTOCOL_ACK:
                    send_packet(conn, lock, MSG_CLIENT_INIT, build_client_init(864, 320))
                elif pkt_type == MSG_SERVER_INIT_DONE:
                    send_packet(conn, lock, MSG_CLIENT_INIT_DONE, b"\x01")
                    print("[dash] handshake complete — requesting frames")
                    send_packet(conn, lock, MSG_FRAMEBUFFER_UPDATE_REQUEST, struct.pack("<IHHHHB", 0, 0, 0, 864, 320, 0))
                elif pkt_type == MSG_PING and len(payload) >= 4:
                    send_packet(conn, lock, MSG_PING_ACK, payload[:4])
                elif pkt_type == MSG_FRAMEBUFFER_UPDATE:
                    now_ns = time.monotonic_ns()
                    key_rtt = ""
                    if active_conn["key_sent_ns"]:
                        rtt_ms = (now_ns - active_conn["key_sent_ns"]) / 1e6
                        key_rtt = f" | key->frame RTT: {rtt_ms:.1f} ms"
                        active_conn["key_sent_ns"] = 0

                    jpeg_data = payload[26:] if len(payload) > 26 and payload[26:28] == b"\xff\xd8" else payload
                    latest_jpeg["data"] = jpeg_data
                    latest_jpeg["seq"] += 1
                    if args.save_latest:
                        with open(args.save_latest, "wb") as fh:
                            fh.write(jpeg_data)

                    frames += 1
                    elapsed = time.monotonic() - window_start
                    if key_rtt or elapsed >= 1.0:
                        fps = frames / max(elapsed, 1e-3)
                        print(f"[dash] frame #{latest_jpeg['seq']} | {len(jpeg_data)/1024:.1f} KB | {fps:.1f} fps{key_rtt}")
                        if elapsed >= 1.0:
                            frames = 0
                            window_start = time.monotonic()

                    # Immediately park next FramebufferUpdateRequest (pull protocol)
                    send_packet(conn, lock, MSG_FRAMEBUFFER_UPDATE_REQUEST, struct.pack("<IHHHHB", 0, 0, 0, 864, 320, 0))
        except (ConnectionError, OSError) as exc:
            print(f"[dash] disconnected: {exc}")
        finally:
            active_conn["sock"] = None
            conn.close()

    def server_loop():
        srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        srv.bind((args.host, args.port))
        srv.listen(1)
        print(f"[dash] listening on {args.host}:{args.port} (864x320 mySPIN simulator)")
        while True:
            conn, addr = srv.accept()
            handle_client(conn, addr)

    threading.Thread(target=server_loop, daemon=True).start()

    if not args.headless:
        try:
            import tkinter as tk
            from PIL import Image, ImageTk

            root = tk.Tk()
            root.title("Kawahari Fake Dash (864x320)")
            root.geometry("864x320")
            root.configure(bg="black")
            label = tk.Label(root, bg="black")
            label.pack(fill=tk.BOTH, expand=True)

            root.bind("<Up>", lambda _e: send_key(30))
            root.bind("<Down>", lambda _e: send_key(31))
            root.bind("<Return>", lambda _e: send_key(12))
            root.bind("<Escape>", lambda _e: send_key(14))

            shown_seq = [0]

            def poll_frame():
                if latest_jpeg["seq"] != shown_seq[0] and latest_jpeg["data"]:
                    shown_seq[0] = latest_jpeg["seq"]
                    img = Image.open(io.BytesIO(latest_jpeg["data"]))
                    photo = ImageTk.PhotoImage(img)
                    label.configure(image=photo)
                    label.image = photo
                root.after(16, poll_frame)

            root.after(16, poll_frame)
            root.mainloop()
            return
        except Exception as exc:
            print(f"[dash] GUI unavailable ({exc}); running headless")

    try:
        while True:
            time.sleep(1.0)
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
