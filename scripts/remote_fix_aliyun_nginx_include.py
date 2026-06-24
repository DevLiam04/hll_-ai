import json
import sys

import paramiko


HOST = "39.104.85.194"
USER = "root"
PASSWORD = "Huyinan063030!"

MAIN_CONF = "/www/server/nginx/conf/nginx.conf"
SITE_CONF = "/www/server/nginx/conf/hll-ai-5173.conf"
INCLUDE_LINE = "    include /www/server/nginx/conf/hll-ai-5173.conf;\n"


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
                main_conf = f.read().decode("utf-8", errors="replace")
        finally:
            sftp.close()

        if INCLUDE_LINE.strip() not in main_conf:
            http_start = main_conf.find("http {")
            if http_start == -1:
                raise RuntimeError("Could not find http block in nginx.conf")

            brace_depth = 0
            close_index = -1
            for index in range(http_start, len(main_conf)):
                char = main_conf[index]
                if char == "{":
                    brace_depth += 1
                elif char == "}":
                    brace_depth -= 1
                    if brace_depth == 0:
                        close_index = index
                        break

            if close_index == -1:
                raise RuntimeError("Could not find end of http block in nginx.conf")

            main_conf = main_conf[:close_index] + "\n" + INCLUDE_LINE + main_conf[close_index:]

            sftp = client.open_sftp()
            try:
                with sftp.file(MAIN_CONF, "w") as f:
                    f.write(main_conf)
            finally:
                sftp.close()

        ensure_ok(client, f"test -f {SITE_CONF}")
        nginx_test = ensure_ok(client, "/opt/nginx/sbin/nginx -t", timeout=120)
        reload_out = ensure_ok(client, "/opt/nginx/sbin/nginx -s reload", timeout=120)

        checks = {
            "nginx_test": nginx_test,
            "reload": reload_out,
        }
        for name, command in {
            "port_5173": "ss -lntp | grep ':5173' || true",
            "frontend_local": "curl -I http://127.0.0.1:5173",
            "api_local": "curl http://127.0.0.1:5173/api/ai/history/chat",
            "main_conf_tail": "tail -n 40 /www/server/nginx/conf/nginx.conf",
        }.items():
            code, out, err = run(client, command, timeout=120)
            checks[name] = {
                "exit_status": code,
                "stdout": out,
                "stderr": err,
            }
    finally:
        client.close()

    json.dump(checks, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
