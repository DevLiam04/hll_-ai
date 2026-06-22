import json
import sys

import paramiko

from remote_probe_aliyun import HOST, PASSWORD, USER


CLEANUP_SCRIPT = r"""
set -eu

echo '--- before df ---'
df -h /

echo '--- before journal ---'
journalctl --disk-usage 2>/dev/null || true

echo '--- before selected files ---'
ls -lh /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip 2>/dev/null || true
du -sh /var/cache/dnf 2>/dev/null || true
docker inspect -f '{{.LogPath}}' kafka-ui 2>/dev/null | while read -r log_path; do
  [ -n "$log_path" ] && ls -lh "$log_path" 2>/dev/null || true
done

echo '--- vacuum journal older than 7 days ---'
journalctl --vacuum-time=7d 2>/dev/null || true

echo '--- clean dnf cache ---'
dnf clean all >/tmp/codex-dnf-clean.out 2>&1 || yum clean all >/tmp/codex-yum-clean.out 2>&1 || true
cat /tmp/codex-dnf-clean.out 2>/dev/null || true
cat /tmp/codex-yum-clean.out 2>/dev/null || true

echo '--- remove rocketmq downloaded zip ---'
rm -f -- /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip

echo '--- keep only last 7 days of kafka-ui docker log ---'
python3 - <<'PY'
from datetime import datetime, timedelta, timezone
from pathlib import Path
import json
import os
import shutil
import subprocess
import sys

try:
    log_path = subprocess.check_output(
        ["docker", "inspect", "-f", "{{.LogPath}}", "kafka-ui"],
        universal_newlines=True,
        stderr=subprocess.DEVNULL,
    ).strip()
except Exception as exc:
    print(f"kafka-ui log path unavailable: {exc}")
    sys.exit(0)

if not log_path:
    print("kafka-ui log path is empty")
    sys.exit(0)

path = Path(log_path)
if not path.exists():
    print(f"kafka-ui log missing: {path}")
    sys.exit(0)

cutoff = datetime.now(timezone.utc) - timedelta(days=7)
tmp = path.with_name(path.name + ".codex-keep7d")
old_size = path.stat().st_size
kept = 0
dropped = 0
unparsed = 0

def parse_docker_time(value: str):
    if not value:
        return None
    value = value.rstrip("Z")
    if "." in value:
        head, tail = value.split(".", 1)
        tail = tail[:6].ljust(6, "0")
        value = f"{head}.{tail}"
        fmt = "%Y-%m-%dT%H:%M:%S.%f"
    else:
        fmt = "%Y-%m-%dT%H:%M:%S"
    return datetime.strptime(value, fmt).replace(tzinfo=timezone.utc)

with path.open("rb") as src, tmp.open("wb") as dst:
    for line in src:
        try:
            item = json.loads(line)
            stamp = parse_docker_time(item.get("time", ""))
        except Exception:
            stamp = None
            unparsed += 1

        if stamp is None or stamp >= cutoff:
            dst.write(line)
            kept += 1
        else:
            dropped += 1

st = path.stat()
os.chown(tmp, st.st_uid, st.st_gid)
os.chmod(tmp, st.st_mode)

with path.open("r+b") as dst, tmp.open("rb") as src:
    shutil.copyfileobj(src, dst)
    dst.truncate()
tmp.unlink()

new_size = path.stat().st_size
print(json.dumps({
    "path": str(path),
    "old_size": old_size,
    "new_size": new_size,
    "kept_lines": kept,
    "dropped_lines": dropped,
    "unparsed_kept_lines": unparsed,
}, ensure_ascii=False))
PY

sync

echo '--- after df ---'
df -h /

echo '--- after journal ---'
journalctl --disk-usage 2>/dev/null || true

echo '--- after selected files ---'
ls -lh /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip 2>/dev/null || true
du -sh /var/cache/dnf 2>/dev/null || true
docker inspect -f '{{.LogPath}}' kafka-ui 2>/dev/null | while read -r log_path; do
  [ -n "$log_path" ] && ls -lh "$log_path" 2>/dev/null || true
done
"""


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
        stdin, stdout, stderr = client.exec_command(CLEANUP_SCRIPT, timeout=300)
        exit_status = stdout.channel.recv_exit_status()
        result = {
            "exit_status": exit_status,
            "stdout": stdout.read().decode("utf-8", errors="replace"),
            "stderr": stderr.read().decode("utf-8", errors="replace"),
        }
    finally:
        client.close()

    json.dump(result, sys.stdout, ensure_ascii=False, indent=2)
    return 0 if result["exit_status"] == 0 else int(result["exit_status"])


if __name__ == "__main__":
    raise SystemExit(main())
