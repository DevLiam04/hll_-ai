import json
import sys
import textwrap

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"

SERVICE_TEXT = textwrap.dedent(
    """\
    [Unit]
    Description=HLL AI Spring Boot Service
    After=network.target mariadb.service redis.service

    [Service]
    Type=simple
    WorkingDirectory=/opt/hll-ai/backend
    ExecStart=/usr/lib/jvm/java-17-openjdk/bin/java -jar /opt/hll-ai/backend/HLL-ai-0.0.1-SNAPSHOT.jar --spring.config.additional-location=file:/opt/hll-ai/backend/application-prod.yaml
    Restart=always
    RestartSec=5
    Environment=OPENAI_API_KEY=

    [Install]
    WantedBy=multi-user.target
    """
)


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


def run(client: paramiko.SSHClient, command: str, timeout: int = 120) -> tuple[int, str, str]:
    stdin, stdout, stderr = client.exec_command(command, timeout=timeout)
    code = stdout.channel.recv_exit_status()
    out = stdout.read().decode("utf-8", errors="replace")
    err = stderr.read().decode("utf-8", errors="replace")
    return code, out, err


def ensure_ok(client: paramiko.SSHClient, command: str, timeout: int = 120) -> str:
    code, out, err = run(client, command, timeout=timeout)
    if code != 0:
        raise RuntimeError(f"Command failed ({code}): {command}\nSTDOUT:\n{out}\nSTDERR:\n{err}")
    return out


def main() -> int:
    client = connect()
    try:
        ensure_ok(client, "systemctl stop hll-ai || true", timeout=60)
        ensure_ok(
            client,
            "dnf install -y java-17-openjdk java-17-openjdk-headless || yum install -y java-17-openjdk java-17-openjdk-headless",
            timeout=1200,
        )
        ensure_ok(client, "mkdir -p /usr/lib/jvm", timeout=60)
        ensure_ok(
            client,
            "if [ ! -x /usr/lib/jvm/java-17-openjdk/bin/java ]; then "
            "JAVA17=$(find /usr/lib/jvm /usr/java -path '*java-17*openjdk*/bin/java' -o -path '*jdk-17*/bin/java' | head -n 1); "
            "if [ -n \"$JAVA17\" ]; then mkdir -p /usr/lib/jvm/java-17-openjdk/bin && ln -sf \"$JAVA17\" /usr/lib/jvm/java-17-openjdk/bin/java; else exit 1; fi; "
            "fi",
            timeout=120,
        )

        sftp = client.open_sftp()
        try:
            with sftp.file("/etc/systemd/system/hll-ai.service", "w") as remote_file:
                remote_file.write(SERVICE_TEXT)
        finally:
            sftp.close()

        ensure_ok(client, "systemctl daemon-reload", timeout=60)
        ensure_ok(client, "systemctl enable hll-ai", timeout=60)
        ensure_ok(client, "systemctl restart hll-ai", timeout=180)

        commands = {
            "java17": "/usr/lib/jvm/java-17-openjdk/bin/java -version",
            "system_java": "java -version",
            "service": "systemctl status hll-ai --no-pager -l | sed -n '1,120p'",
            "port18080": "ss -lntp | grep ':18080' || true",
            "app_health": "curl -I http://127.0.0.1:18080 || true",
            "frontend_5173": "curl -I http://127.0.0.1:5173 || true",
            "api_5173": "curl http://127.0.0.1:5173/api/ai/history/chat || true",
        }
        results = {}
        for name, command in commands.items():
            code, out, err = run(client, command, timeout=120)
            results[name] = {"exit_status": code, "stdout": out, "stderr": err}
    finally:
        client.close()

    json.dump(results, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
