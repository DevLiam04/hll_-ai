import json
import sys

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"

SCRIPT = r"""
python3 - <<'PY'
import os
import shutil
import zipfile

frontend_dir = '/opt/hll-ai/frontend'
zip_path = '/opt/hll-ai/upload/frontend.zip'

for name in os.listdir(frontend_dir):
    path = os.path.join(frontend_dir, name)
    if os.path.isdir(path):
        shutil.rmtree(path)
    else:
        os.remove(path)

with zipfile.ZipFile(zip_path) as zf:
    for member in zf.infolist():
        normalized = member.filename.replace('\\', '/').lstrip('/')
        if not normalized:
            continue
        target = os.path.join(frontend_dir, normalized)
        if member.is_dir() or normalized.endswith('/'):
            os.makedirs(target, exist_ok=True)
            continue
        os.makedirs(os.path.dirname(target), exist_ok=True)
        with zf.open(member) as src, open(target, 'wb') as dst:
            shutil.copyfileobj(src, dst)
PY
"""


COMMANDS = {
    "tree": "find /opt/hll-ai/frontend -maxdepth 3 -type f | sort | sed -n '1,200p'",
    "asset_js": "head -n 5 /opt/hll-ai/frontend/assets/index-XFv7RfAf.js",
    "curl_home": "curl -I http://127.0.0.1:5173",
    "curl_js": "curl -I http://127.0.0.1:5173/assets/index-XFv7RfAf.js",
    "curl_css": "curl -I http://127.0.0.1:5173/assets/index-DgabChIW.css",
    "curl_api": "curl http://127.0.0.1:5173/api/ai/history/chat",
}


def run_command(client: paramiko.SSHClient, command: str, timeout: int = 180) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=timeout)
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
        unpack = run_command(client, SCRIPT, timeout=300)
        if unpack["exit_status"] != 0:
            raise RuntimeError(json.dumps(unpack, ensure_ascii=False, indent=2))
        results = {"unpack": unpack}
        for name, command in COMMANDS.items():
            results[name] = run_command(client, command, timeout=180)
    finally:
        client.close()

    json.dump(results, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
