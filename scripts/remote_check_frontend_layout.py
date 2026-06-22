import json
import sys

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"


COMMANDS = {
    "frontend_ls": "ls -la /opt/hll-ai/frontend && echo ==== && ls -la /opt/hll-ai/frontend/assets || true",
    "frontend_tree": "find /opt/hll-ai/frontend -maxdepth 3 -type f | sort | sed -n '1,200p'",
    "zip_list": "python3 - <<'PY'\nimport zipfile\nz=zipfile.ZipFile('/opt/hll-ai/upload/frontend.zip')\nfor name in z.namelist()[:120]:\n    print(name)\nPY",
    "index_html": "sed -n '1,80p' /opt/hll-ai/frontend/index.html",
    "asset_js": "head -n 5 /opt/hll-ai/frontend/assets/index-XFv7RfAf.js || true",
}


def run_command(client: paramiko.SSHClient, command: str) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=120)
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
