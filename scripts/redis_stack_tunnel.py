import os
import select
import socket
import threading

import paramiko


SSH_HOST = os.getenv("HLL_AI_SSH_HOST", "39.104.85.194")
SSH_USER = os.getenv("HLL_AI_SSH_USER", "root")
SSH_PASSWORD = os.getenv("HLL_AI_SSH_PASSWORD")
LOCAL_HOST = os.getenv("HLL_AI_REDIS_TUNNEL_LOCAL_HOST", "127.0.0.1")
LOCAL_PORT = int(os.getenv("HLL_AI_REDIS_TUNNEL_LOCAL_PORT", "6381"))
REMOTE_HOST = os.getenv("HLL_AI_REDIS_TUNNEL_REMOTE_HOST", "127.0.0.1")
REMOTE_PORT = int(os.getenv("HLL_AI_REDIS_TUNNEL_REMOTE_PORT", "6381"))


def relay(local_sock: socket.socket, transport: paramiko.Transport) -> None:
    channel = transport.open_channel(
        "direct-tcpip",
        (REMOTE_HOST, REMOTE_PORT),
        local_sock.getsockname(),
    )
    try:
        while True:
            readable, _, _ = select.select([local_sock, channel], [], [])
            if local_sock in readable:
                data = local_sock.recv(16384)
                if not data:
                    break
                channel.sendall(data)
            if channel in readable:
                data = channel.recv(16384)
                if not data:
                    break
                local_sock.sendall(data)
    finally:
        channel.close()
        local_sock.close()


def main() -> int:
    if not SSH_PASSWORD:
        raise RuntimeError("Set HLL_AI_SSH_PASSWORD before starting the Redis Stack tunnel.")

    client = paramiko.SSHClient()
    client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
    client.connect(
        SSH_HOST,
        username=SSH_USER,
        password=SSH_PASSWORD,
        timeout=20,
        banner_timeout=20,
        auth_timeout=20,
        look_for_keys=False,
        allow_agent=False,
    )

    transport = client.get_transport()
    listener = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    listener.bind((LOCAL_HOST, LOCAL_PORT))
    listener.listen(16)
    print(
        f"Redis Stack tunnel ready: {LOCAL_HOST}:{LOCAL_PORT} -> "
        f"{SSH_HOST}:{REMOTE_HOST}:{REMOTE_PORT}",
        flush=True,
    )

    try:
        while True:
            local_sock, _ = listener.accept()
            threading.Thread(target=relay, args=(local_sock, transport), daemon=True).start()
    finally:
        listener.close()
        client.close()


if __name__ == "__main__":
    raise SystemExit(main())
