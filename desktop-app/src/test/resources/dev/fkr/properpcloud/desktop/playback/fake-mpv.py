#!/usr/bin/env python3
"""Minimal mpv IPC peer: real AF_UNIX connections, replies and asynchronous load events."""
import json
import selectors
import socket
import sys
from pathlib import Path

socket_path = next(arg.split("=", 1)[1] for arg in sys.argv if arg.startswith("--input-ipc-server="))
log = Path(socket_path).parent / "commands.jsonl"
server = socket.socket(socket.AF_UNIX)
server.bind(socket_path)
server.listen()
selector = selectors.DefaultSelector()
selector.register(server, selectors.EVENT_READ)
connections = {}
paused = False
idle = True
entry = 0
media = ""

def send(conn, value):
    try:
        conn.sendall((json.dumps(value) + "\n").encode())
    except OSError:
        pass

def event(origin, value):
    for conn in list(connections):
        if conn is not origin:
            send(conn, value)

def handle(conn, request):
    global paused, idle, entry, media
    command = request["command"]
    with log.open("a", encoding="utf-8") as stream:
        stream.write(json.dumps({"command": command, "paused": paused}) + "\n")
    data = None
    error = "success"
    if command[0] == "set_property":
        if command[1] == "pause":
            paused = command[2]
            if not paused and "ends-by-itself" in media:
                idle = True
                event(conn, {"event": "end-file", "reason": "eof", "playlist_entry_id": entry})
    elif command[0] == "loadfile":
        entry += 1
        media = command[1]
        idle = False
        data = {"playlist_entry_id": entry}
        event(conn, {"event": "start-file", "playlist_entry_id": entry})
        event(conn, {"event": "file-loaded"})
    elif command[0] == "get_property":
        data = {"pause": paused, "idle-active": idle, "eof-reached": False,
                "time-pos": 0.0, "duration": 30.0, "speed": 1.0, "volume": 100.0,
                "track-list": [{"type": "audio"}]}.get(command[1])
        # Real mpv reports these as unavailable once it is idle.
        if idle and command[1] in ("time-pos", "duration", "eof-reached"):
            data, error = None, "property unavailable"
    elif command[0] == "seek" and (idle or "seek-failure" in media):
        error = "error running command"
    elif command[0] == "stop":
        idle = True
    send(conn, {"request_id": request["request_id"], "error": error, "data": data})

while True:
    for key, _ in selector.select():
        if key.fileobj is server:
            conn, _ = server.accept()
            connections[conn] = b""
            selector.register(conn, selectors.EVENT_READ)
        else:
            conn = key.fileobj
            chunk = conn.recv(65536)
            if not chunk:
                selector.unregister(conn)
                connections.pop(conn, None)
                conn.close()
                continue
            connections[conn] += chunk
            while b"\n" in connections[conn]:
                line, connections[conn] = connections[conn].split(b"\n", 1)
                handle(conn, json.loads(line))
