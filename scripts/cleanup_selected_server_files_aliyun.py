import json
import shlex
import sys

import paramiko

from remote_probe_aliyun import HOST, PASSWORD, USER


DELETE_PATHS = [
    "/root/jdk-21_linux-x64_bin.tar.gz",
    "/var/log/messages-20260531",
    "/var/log/messages-20260607",
]


def connect() -> paramiko.SSHClient:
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
    return client


def run(client: paramiko.SSHClient, command: str, timeout: int = 120) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=timeout)
    code = stdout.channel.recv_exit_status()
    return {
        "exit_status": code,
        "stdout": stdout.read().decode("utf-8", errors="replace"),
        "stderr": stderr.read().decode("utf-8", errors="replace"),
    }


def main() -> int:
    quoted_paths = " ".join(shlex.quote(path) for path in DELETE_PATHS)
    script = f"""
set -eu
echo '--- before df ---'
df -h /
echo '--- before files ---'
for path in {quoted_paths}; do
  if [ -e "$path" ]; then
    ls -lh "$path"
  else
    echo "missing $path"
  fi
done
rm -f -- {quoted_paths}
sync
echo '--- after df ---'
df -h /
echo '--- remaining related files ---'
ls -lh /root/jdk-21_linux-x64_bin.tar.gz 2>/dev/null || true
ls -lh /var/log/messages /var/log/messages-* 2>/dev/null || true
"""

    client = connect()
    try:
        result = run(client, script, timeout=180)
    finally:
        client.close()

    json.dump(result, sys.stdout, ensure_ascii=False, indent=2)
    return 0 if result["exit_status"] == 0 else int(result["exit_status"])


if __name__ == "__main__":
    raise SystemExit(main())
