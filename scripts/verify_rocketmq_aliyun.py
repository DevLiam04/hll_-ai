import json
import sys

import paramiko

from remote_probe_aliyun import HOST, PASSWORD, USER


COMMANDS = {
    "services": "systemctl is-active rocketmq-namesrv rocketmq-broker && systemctl is-enabled rocketmq-namesrv rocketmq-broker",
    "ports": "ss -lntp | egrep ':(9876|10911|10909|8081)\\b' || true",
    "broker_boot_log": "grep -h 'boot success' /root/logs/rocketmqlogs/broker.log /root/logs/rocketmqlogs/namesrv.log 2>/dev/null | tail -n 20 || true",
    "broker_status_local": "cd /opt/rocketmq/current && NAMESRV_ADDR=127.0.0.1:9876 sh bin/mqadmin brokerStatus -b 127.0.0.1:10911 | sed -n '1,80p'",
    "cluster": "cd /opt/rocketmq/current && NAMESRV_ADDR=127.0.0.1:9876 sh bin/mqadmin clusterList -n 127.0.0.1:9876 | sed -n '1,60p'",
    "memory": "free -h && ps -eo pid,pmem,rss,comm,args --sort=-rss | sed -n '1,12p'",
    "disk": "df -h / /opt 2>/dev/null || df -h /",
}


def run_command(client: paramiko.SSHClient, command: str) -> dict:
    stdin, stdout, stderr = client.exec_command(command, timeout=90)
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
