import io
import posixpath
import sys
import textwrap
from pathlib import Path

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"

LOCAL_JAR = Path(r"D:\temp\HLL-ai\target\HLL-ai-0.0.1-SNAPSHOT.jar")
LOCAL_FRONTEND_ZIP = Path(r"D:\temp\HLL-ai\hll-ai-frontend-html.zip")

REMOTE_BASE = "/opt/hll-ai"
REMOTE_FRONTEND_DIR = f"{REMOTE_BASE}/frontend"
REMOTE_BACKEND_DIR = f"{REMOTE_BASE}/backend"
REMOTE_UPLOAD_DIR = f"{REMOTE_BASE}/upload"
REMOTE_JAR = f"{REMOTE_BACKEND_DIR}/HLL-ai-0.0.1-SNAPSHOT.jar"
REMOTE_FRONTEND_ZIP = f"{REMOTE_UPLOAD_DIR}/frontend.zip"
REMOTE_APP_YAML = f"{REMOTE_BACKEND_DIR}/application-prod.yaml"
REMOTE_ENV_FILE = f"{REMOTE_BACKEND_DIR}/.env"
REMOTE_SYSTEMD_SERVICE = "/etc/systemd/system/hll-ai.service"
REMOTE_NGINX_CONF = "/www/server/nginx/conf/hll-ai-5173.conf"
REMOTE_KNOWLEDGE_DIR = f"{REMOTE_BACKEND_DIR}/uploads/knowledge"

APP_YAML = textwrap.dedent(
    f"""\
    spring:
      application:
        name: HLL-ai
      autoconfigure:
        exclude:
          - org.springframework.ai.vectorstore.redis.autoconfigure.RedisVectorStoreAutoConfiguration
      ai:
        ollama:
          base-url: http://localhost:11434
          chat:
            model: deepseek-r1:7b
        openai:
          base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
          api-key: ${{OPENAI_API_KEY:}}
          chat:
            model: qwen3.7-plus
          embedding:
            options:
              model: text-embedding-v3
              dimensions: 1024
        vectorstore:
          redis:
            index-name: hll_ai_knowledge_index
            initialize-schema: true
            prefix: "hll-ai:knowledge:doc:"
      data:
        redis:
          host: 39.104.85.194
          port: 6379
          database: 1
          client-type: jedis
      datasource:
        driver-class-name: com.mysql.cj.jdbc.Driver
        url: jdbc:mysql://127.0.0.1:3306/itheima?useSSL=false&serverTimezone=UTC
        username: root
        password: 123456
    server:
      port: 18080
    logging:
      level:
        org.springframework.ai: debug
        com.atguigu.hllai: debug

    hll-ai:
      knowledge:
        upload-dir: {REMOTE_KNOWLEDGE_DIR}
    """
)

SYSTEMD_SERVICE = textwrap.dedent(
    f"""\
    [Unit]
    Description=HLL AI Spring Boot Service
    After=network.target mariadb.service redis.service

    [Service]
    Type=simple
    WorkingDirectory={REMOTE_BACKEND_DIR}
    ExecStart=/usr/bin/java -jar {REMOTE_JAR} --spring.config.additional-location=file:{REMOTE_APP_YAML}
    Restart=always
    RestartSec=5
    EnvironmentFile=-{REMOTE_ENV_FILE}

    [Install]
    WantedBy=multi-user.target
    """
)

NGINX_CONF = textwrap.dedent(
    f"""\
    server {{
        listen 5173;
        server_name 39.104.85.194;

        root {REMOTE_FRONTEND_DIR};
        index index.html;

        location / {{
            try_files $uri $uri/ /index.html;
        }}

        location /api/ {{
            rewrite ^/api/(.*)$ /$1 break;
            proxy_pass http://127.0.0.1:18080;
            proxy_http_version 1.1;
            proxy_set_header Host $host;
            proxy_set_header X-Real-IP $remote_addr;
            proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
            proxy_set_header X-Forwarded-Proto $scheme;
        }}
    }}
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


def upload_file(sftp: paramiko.SFTPClient, local_path: Path, remote_path: str) -> None:
    sftp.put(str(local_path), remote_path)


def upload_text(sftp: paramiko.SFTPClient, content: str, remote_path: str) -> None:
    with sftp.file(remote_path, "w") as remote_file:
        remote_file.write(content)


def preserve_openai_env(client: paramiko.SSHClient) -> None:
    script = f"""python3 - <<'PY'
from pathlib import Path
import re

env_file = Path({REMOTE_ENV_FILE!r})
service_file = Path({REMOTE_SYSTEMD_SERVICE!r})

value = ""
if env_file.exists():
    for line in env_file.read_text(encoding="utf-8", errors="ignore").splitlines():
        if line.startswith("OPENAI_API_KEY="):
            value = line.split("=", 1)[1].strip().strip('"').strip("'")
            break

if not value and service_file.exists():
    text = service_file.read_text(encoding="utf-8", errors="ignore")
    match = re.search(r"OPENAI_API_KEY=([^\\s]+)", text)
    if match:
        value = match.group(1).strip().strip('"').strip("'")

if value:
    env_file.parent.mkdir(parents=True, exist_ok=True)
    env_file.write_text(f"OPENAI_API_KEY={{value}}\\n", encoding="utf-8")
    env_file.chmod(0o600)
PY"""
    ensure_ok(client, script)


def main() -> int:
    if not LOCAL_JAR.exists():
        raise FileNotFoundError(f"Backend jar not found: {LOCAL_JAR}")
    if not LOCAL_FRONTEND_ZIP.exists():
        raise FileNotFoundError(f"Frontend zip not found: {LOCAL_FRONTEND_ZIP}")

    client = connect()
    try:
        ensure_ok(
            client,
            f"mkdir -p {REMOTE_FRONTEND_DIR} {REMOTE_BACKEND_DIR} {REMOTE_UPLOAD_DIR} {REMOTE_KNOWLEDGE_DIR}",
        )
        preserve_openai_env(client)

        sftp = client.open_sftp()
        try:
            upload_file(sftp, LOCAL_JAR, REMOTE_JAR)
            upload_file(sftp, LOCAL_FRONTEND_ZIP, REMOTE_FRONTEND_ZIP)
            upload_text(sftp, APP_YAML, REMOTE_APP_YAML)
            upload_text(sftp, SYSTEMD_SERVICE, REMOTE_SYSTEMD_SERVICE)
            upload_text(sftp, NGINX_CONF, REMOTE_NGINX_CONF)
        finally:
            sftp.close()

        ensure_ok(
            client,
            "if java -version 2>&1 | grep 'version \"1\\.8' >/dev/null; then "
            "dnf install -y java-17-openjdk java-17-openjdk-headless || yum install -y java-17-openjdk java-17-openjdk-headless; "
            "alternatives --set java /usr/lib/jvm/java-17-openjdk/bin/java || true; "
            "fi",
            timeout=900,
        )
        ensure_ok(
            client,
            f"python3 - <<'PY'\nimport zipfile\nwith zipfile.ZipFile('{REMOTE_FRONTEND_ZIP}') as z:\n    z.extractall('{REMOTE_FRONTEND_DIR}')\nPY",
        )
        ensure_ok(client, "systemctl daemon-reload")
        ensure_ok(client, "systemctl enable hll-ai")
        ensure_ok(client, "systemctl restart hll-ai", timeout=180)
        ensure_ok(client, "/opt/nginx/sbin/nginx -t", timeout=120)
        ensure_ok(client, "/opt/nginx/sbin/nginx -s reload", timeout=120)

        status_commands = {
            "backend_service": "systemctl status hll-ai --no-pager -l | sed -n '1,80p'",
            "backend_port": "ss -lntp | grep ':18080' || true",
            "frontend_port": "ss -lntp | grep ':5173' || true",
            "frontend_http": "curl -I http://127.0.0.1:5173",
            "api_http": "curl http://127.0.0.1:5173/api/ai/history/chat",
        }
        for name, command in status_commands.items():
            code, out, err = run(client, command, timeout=120)
            sys.stdout.write(f"\n===== {name} (exit {code}) =====\n")
            sys.stdout.write(out)
            if err:
                sys.stdout.write("\n[stderr]\n")
                sys.stdout.write(err)
    finally:
        client.close()

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
