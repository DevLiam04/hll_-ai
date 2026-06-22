import json
import sys

import paramiko

from remote_probe_aliyun import HOST, PASSWORD, USER


COMMANDS = {
    "disk": "df -h / /opt 2>/dev/null || df -h /",
    "rocketmq_tree": "find /opt/rocketmq -maxdepth 3 -type f -o -type l 2>/dev/null | sort | sed -n '1,120p' || true",
    "archive": "if [ -f /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip ]; then ls -lh /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip; stat -c '%s bytes' /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip; unzip -tq /opt/rocketmq/rocketmq-all-5.5.0-bin-release.zip >/tmp/rocketmq-check-unzip.out 2>&1; echo unzip_exit=$?; cat /tmp/rocketmq-check-unzip.out; else echo missing; fi",
    "current": "readlink -f /opt/rocketmq/current 2>/dev/null || true; ls -ld /opt/rocketmq/current 2>/dev/null || true",
    "services": "systemctl status rocketmq-namesrv rocketmq-broker --no-pager -l 2>&1 | sed -n '1,180p' || true",
    "ports": "ss -lntp | egrep ':(9876|10911|10909|8081)\\b' || true",
    "processes": "ps -ef | grep -E 'rocketmq|mqnamesrv|mqbroker' | grep -v grep || true",
    "memory": "free -h && echo '--- top memory ---' && ps -eo pid,ppid,pmem,rss,vsz,comm,args --sort=-rss | sed -n '1,18p'",
    "broker_jvm_options": "grep -nE 'JAVA_OPT|Xms|Xmx|Xmn|MaxDirectMemorySize' /opt/rocketmq/current/bin/runbroker.sh | sed -n '1,180p'",
    "kernel_oom": "dmesg -T 2>/dev/null | grep -Ei 'killed process|out of memory|oom' | tail -n 40 || true",
    "broker_journal": "journalctl -u rocketmq-broker --no-pager -n 120 2>&1 || true",
    "logs": "find /opt/rocketmq/logs /root/logs -type f 2>/dev/null | sort | tail -n 20",
}


def run_command(client: paramiko.SSHClient, command: str) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=60)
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
