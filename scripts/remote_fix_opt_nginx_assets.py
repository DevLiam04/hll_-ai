import json
import re
import sys

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"

MAIN_CONF = "/opt/nginx/conf/nginx.conf"

SERVER_BLOCK = """server {
        listen       5173;
        server_name  39.104.85.194;

        root   /opt/hll-ai/frontend;
        index  index.html;

        location /assets/ {
            alias /opt/hll-ai/frontend/assets/;
            try_files $uri =404;
        }

        location = /favicon.ico {
            root /opt/hll-ai/frontend;
            try_files /favicon.ico =404;
        }

        location = /pdf.worker.js {
            root /opt/hll-ai/frontend;
            try_files /pdf.worker.js =404;
        }

        location = /50x.html {
            root /opt/hll-ai/frontend;
        }

        location /api/ {
            rewrite ^/api/(.*)$ /$1 break;
            proxy_pass http://127.0.0.1:18080;
            proxy_http_version 1.1;
            proxy_set_header Host $host;
            proxy_set_header X-Real-IP $remote_addr;
            proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
            proxy_set_header X-Forwarded-Proto $scheme;
        }

        location / {
            try_files $uri $uri/ /index.html;
        }
    }"""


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


def ensure_ok(client: paramiko.SSHClient, command: str, timeout: int = 120) -> str:
    result = run(client, command, timeout)
    if result["exit_status"] != 0:
        raise RuntimeError(json.dumps({"command": command, **result}, ensure_ascii=False, indent=2))
    return result["stdout"]


def main() -> int:
    client = connect()
    try:
        sftp = client.open_sftp()
        try:
            with sftp.file(MAIN_CONF, "r") as f:
                content = f.read().decode("utf-8", errors="replace")
        finally:
            sftp.close()

        pattern = re.compile(
            r"server \{\s*listen\s+5173;.*?proxy_pass http://127\.0\.0\.1:18080;.*?\n\s*\}",
            re.DOTALL,
        )
        if pattern.search(content):
            content = pattern.sub(SERVER_BLOCK, content)
        else:
            http_start = content.find("http {")
            if http_start == -1:
                raise RuntimeError("Could not find http block in nginx.conf")
            depth = 0
            close_index = -1
            for index in range(http_start, len(content)):
                char = content[index]
                if char == "{":
                    depth += 1
                elif char == "}":
                    depth -= 1
                    if depth == 0:
                        close_index = index
                        break
            if close_index == -1:
                raise RuntimeError("Could not find end of http block in nginx.conf")
            content = content[:close_index] + "\n\n    " + SERVER_BLOCK + "\n" + content[close_index:]

        sftp = client.open_sftp()
        try:
            with sftp.file(MAIN_CONF, "w") as f:
                f.write(content)
        finally:
            sftp.close()

        results = {
            "nginx_test": {"stdout": ensure_ok(client, "/opt/nginx/sbin/nginx -t", 120)},
            "nginx_reload": {"stdout": ensure_ok(client, "/opt/nginx/sbin/nginx -s reload", 120)},
        }
        for name, command in {
            "asset_js": "curl -I http://127.0.0.1:5173/assets/index-XFv7RfAf.js",
            "asset_css": "curl -I http://127.0.0.1:5173/assets/index-DgabChIW.css",
            "home": "curl -I http://127.0.0.1:5173",
            "api": "curl http://127.0.0.1:5173/api/ai/history/chat",
            "listen": "ss -lntp | grep ':5173' || true",
        }.items():
            results[name] = run(client, command, 120)
    finally:
        client.close()

    json.dump(results, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
