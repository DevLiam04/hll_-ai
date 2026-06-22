import json
import sys

import paramiko

from remote_probe_aliyun import HOST, PASSWORD, USER


COMMANDS = {
    "df": "df -hT",
    "root_top": "du -xh --max-depth=1 / 2>/dev/null | sort -h | tail -n 30",
    "opt_top": "du -xh --max-depth=2 /opt 2>/dev/null | sort -h | tail -n 40",
    "root_home_top": "du -xh --max-depth=2 /root 2>/dev/null | sort -h | tail -n 50",
    "var_top": "du -xh --max-depth=2 /var 2>/dev/null | sort -h | tail -n 50",
    "www_top": "du -xh --max-depth=3 /www 2>/dev/null | sort -h | tail -n 50",
    "tmp_top": "du -xh --max-depth=2 /tmp /var/tmp 2>/dev/null | sort -h | tail -n 40",
    "logs_top": "du -xh --max-depth=2 /var/log /root/logs /www/wwwlogs /opt/rocketmq/logs 2>/dev/null | sort -h | tail -n 60",
    "rocketmq": "du -xh --max-depth=3 /opt/rocketmq 2>/dev/null | sort -h | tail -n 60",
    "mysql": "du -xh --max-depth=2 /var/lib/mysql /www/server/data /www/server/mysql 2>/dev/null | sort -h | tail -n 50",
    "redis": "du -xh --max-depth=2 /var/lib/redis /www/server/redis /root/redis /opt/redis 2>/dev/null | sort -h | tail -n 40",
    "docker": "if command -v docker >/dev/null 2>&1; then docker system df 2>/dev/null || true; docker ps -a --size 2>/dev/null || true; else echo 'docker_not_installed'; fi",
    "journal": "journalctl --disk-usage 2>/dev/null || true",
    "package_cache": "du -xh --max-depth=2 /var/cache/dnf /var/cache/yum /var/cache 2>/dev/null | sort -h | tail -n 50",
    "large_files": "find / -xdev -type f -size +100M -printf '%s\\t%p\\n' 2>/dev/null | sort -n | tail -n 80",
    "old_archives": "find / -xdev -type f \\( -name '*.zip' -o -name '*.tar' -o -name '*.tar.gz' -o -name '*.tgz' -o -name '*.bak' -o -name '*.old' -o -name '*.log.*' \\) -printf '%s\\t%p\\n' 2>/dev/null | sort -n | tail -n 80",
    "services": "systemctl --type=service --state=running --no-pager --no-legend 2>/dev/null | awk '{print $1}' | sort | sed -n '1,120p'",
}


def run_command(client: paramiko.SSHClient, command: str) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=180)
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
