import json
import sys

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"

MAIN_CONF = "/opt/nginx/conf/nginx.conf"
SITE_INCLUDE = """

    server {
        listen       5173;
        server_name  39.104.85.194;

        root   /opt/hll-ai/frontend;
        index  index.html;

        location / {
            try_files $uri $uri/ /index.html;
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
    }
"""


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
        sftp = client.open_sftp()
        try:
            with sftp.file(MAIN_CONF, "r") as f:
                content = f.read().decode("utf-8", errors="replace")
        finally:
            sftp.close()

        if "listen       5173;" not in content:
            http_start = content.find("http {")
            if http_start == -1:
                raise RuntimeError("Could not find http block in opt nginx.conf")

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
                raise RuntimeError("Could not find end of http block in opt nginx.conf")

            content = content[:close_index] + SITE_INCLUDE + "\n" + content[close_index:]

            sftp = client.open_sftp()
            try:
                with sftp.file(MAIN_CONF, "w") as f:
                    f.write(content)
            finally:
                sftp.close()

        test_out = ensure_ok(client, "/opt/nginx/sbin/nginx -t", timeout=120)
        reload_out = ensure_ok(client, "/opt/nginx/sbin/nginx -s reload", timeout=120)

        results = {
            "nginx_test": test_out,
            "nginx_reload": reload_out,
        }
        for name, command in {
            "ss_5173": "ss -lntp | grep ':5173' || true",
            "curl_5173": "curl -I http://127.0.0.1:5173",
            "curl_api": "curl http://127.0.0.1:5173/api/ai/history/chat",
            "tail_conf": "tail -n 80 /opt/nginx/conf/nginx.conf",
        }.items():
            code, out, err = run(client, command, timeout=120)
            results[name] = {"exit_status": code, "stdout": out, "stderr": err}
    finally:
        client.close()

    json.dump(results, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
