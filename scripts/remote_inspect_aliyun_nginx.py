import json
import sys

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"


COMMANDS = {
    "nginx_conf": "nginx -T 2>&1 | sed -n '1,260p'",
    "nginx_ps": "ps -ef | grep nginx | grep -v grep",
    "port_8080": "ss -lntp | grep ':8080' || true",
    "port_5173": "ss -lntp | grep ':5173' || true",
    "java_processes": "ps -ef | grep java | grep -v grep || true",
}


def run_command(client: paramiko.SSHClient, command: str) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=40)
    exit_status = stdout.channel.recv_exit_status()
    return {
        "exit_status": exit_status,
        "stdout": stdout.read().decode("utf-8", errors="replace"),
        "stderr": stderr.read().decode("utf-8", errors="replace"),
    }


def main() -> int:
    client = paramiko.SSHClient()
    client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
    client.connect(
        hostname=HOST,
        username=USER,
        password=PASSWORD,
        timeout=20,
        banner_timeout=20,
        auth_timeout=20,
        look_for_keys=False,
        allow_agent=False,
    )
    try:
        results = {name: run_command(client, command) for name, command in COMMANDS.items()}
    finally:
        client.close()

    json.dump(results, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
