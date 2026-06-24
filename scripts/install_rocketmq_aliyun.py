import json
import sys
import textwrap

import paramiko

from remote_probe_aliyun import HOST, PASSWORD, USER


VERSION = "5.5.0"
DOWNLOAD_URL = (
    f"https://downloads.apache.org/rocketmq/{VERSION}/"
    f"rocketmq-all-{VERSION}-bin-release.zip"
)
ARCHIVE_URL = (
    f"https://archive.apache.org/dist/rocketmq/{VERSION}/"
    f"rocketmq-all-{VERSION}-bin-release.zip"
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


def upload_text(sftp: paramiko.SFTPClient, content: str, remote_path: str) -> None:
    with sftp.file(remote_path, "w") as remote_file:
        remote_file.write(content)


INSTALL_SCRIPT = textwrap.dedent(
    f"""\
    set -euo pipefail

    VERSION={VERSION!r}
    BASE=/opt/rocketmq
    ZIP="$BASE/rocketmq-all-$VERSION-bin-release.zip"
    SHA="$ZIP.sha512"
    CONF_DIR="$BASE/conf"
    STORE_DIR="$BASE/store"
    LOG_DIR="$BASE/logs"
    CURRENT="$BASE/current"
    URL={DOWNLOAD_URL!r}
    ARCHIVE_URL={ARCHIVE_URL!r}

    mkdir -p "$BASE" "$CONF_DIR" "$STORE_DIR" "$LOG_DIR"

    if ! command -v unzip >/dev/null 2>&1; then
      (dnf install -y unzip || yum install -y unzip)
    fi
    if ! command -v curl >/dev/null 2>&1; then
      (dnf install -y curl || yum install -y curl)
    fi

    java -version >/tmp/rocketmq-java-version.txt 2>&1

    if [ -s "$ZIP" ]; then
      zip_size="$(stat -c%s "$ZIP" 2>/dev/null || echo 0)"
      if [ "$zip_size" -lt 50000000 ] || ! unzip -tq "$ZIP" >/tmp/rocketmq-zip-check.txt 2>&1; then
        echo "Removing invalid cached RocketMQ archive: $ZIP ($zip_size bytes)"
        rm -f "$ZIP"
      fi
    fi

    if [ ! -s "$ZIP" ]; then
      curl -fL --retry 3 --retry-delay 2 -o "$ZIP" "$URL" || \\
        curl -fL --retry 3 --retry-delay 2 -o "$ZIP" "$ARCHIVE_URL"
    fi

    zip_size="$(stat -c%s "$ZIP" 2>/dev/null || echo 0)"
    if [ "$zip_size" -lt 50000000 ] || ! unzip -tq "$ZIP" >/tmp/rocketmq-zip-check.txt 2>&1; then
      echo "RocketMQ archive download is invalid: $ZIP ($zip_size bytes)" >&2
      cat /tmp/rocketmq-zip-check.txt >&2 || true
      exit 10
    fi

    if [ ! -s "$SHA" ]; then
      curl -fL --retry 3 --retry-delay 2 -o "$SHA" "$URL.sha512" || \\
        curl -fL --retry 3 --retry-delay 2 -o "$SHA" "$ARCHIVE_URL.sha512" || true
    fi

    if [ -s "$SHA" ]; then
      cd "$BASE"
      if ! sha512sum -c "$(basename "$SHA")" >/tmp/rocketmq-sha512-check.txt 2>&1; then
        expected="$(grep -Eo '[A-Fa-f0-9]{{128}}' "$SHA" | head -n 1 || true)"
        actual="$(sha512sum "$(basename "$ZIP")" | awk '{{print $1}}')"
        test -n "$expected" && test "$expected" = "$actual"
      fi
    fi

    rm -rf "$BASE/rocketmq-all-$VERSION-bin-release"
    unzip -q -o "$ZIP" -d "$BASE"

    FOUND_HOME="$(find "$BASE" -maxdepth 3 -type f -path '*/bin/mqbroker' -print -quit | sed 's#/bin/mqbroker##')"
    test -n "$FOUND_HOME"
    ln -sfn "$FOUND_HOME" "$CURRENT"
    chmod +x "$CURRENT"/bin/*

    cp "$CURRENT/bin/runserver.sh" "$CURRENT/bin/runserver.sh.codex-bak" || true
    cp "$CURRENT/bin/runbroker.sh" "$CURRENT/bin/runbroker.sh.codex-bak" || true
    sed -i -E 's/-Xms[0-9]+[gGmM] -Xmx[0-9]+[gGmM] -Xmn[0-9]+[gGmM]/-Xms256m -Xmx256m -Xmn128m/g' "$CURRENT/bin/runserver.sh"
    sed -i -E 's/-Xms[0-9]+[gGmM] -Xmx[0-9]+[gGmM] -Xmn[0-9]+[gGmM]/-Xms256m -Xmx256m -Xmn128m/g' "$CURRENT/bin/runbroker.sh"
    sed -i -E 's/-server -Xms[0-9]+[gGmM] -Xmx[0-9]+[gGmM]/-server -Xms256m -Xmx256m/g' "$CURRENT/bin/runbroker.sh"
    sed -i -E 's/-Xmn[0-9]+[gGmM]/-Xmn128m/g' "$CURRENT/bin/runbroker.sh"
    sed -i -E 's/-XX:MaxDirectMemorySize=[0-9]+[gGmM]/-XX:MaxDirectMemorySize=256m/g' "$CURRENT/bin/runbroker.sh"
    sed -i -E 's/ -XX:\+AlwaysPreTouch//g' "$CURRENT/bin/runbroker.sh"

    cat > "$CONF_DIR/broker.conf" <<'EOF'
    brokerClusterName=DefaultCluster
    brokerName=broker-a
    brokerId=0
    namesrvAddr=127.0.0.1:9876
    brokerIP1=39.104.85.194
    listenPort=10911
    storePathRootDir=/opt/rocketmq/store
    storePathCommitLog=/opt/rocketmq/store/commitlog
    storePathConsumeQueue=/opt/rocketmq/store/consumequeue
    storePathIndex=/opt/rocketmq/store/index
    storeCheckpoint=/opt/rocketmq/store/checkpoint
    abortFile=/opt/rocketmq/store/abort
    autoCreateTopicEnable=true
    autoCreateSubscriptionGroup=true
    deleteWhen=04
    fileReservedTime=24
    brokerRole=ASYNC_MASTER
    flushDiskType=ASYNC_FLUSH
    diskMaxUsedSpaceRatio=85
    EOF

    cat > /etc/systemd/system/rocketmq-namesrv.service <<'EOF'
    [Unit]
    Description=Apache RocketMQ NameServer
    After=network.target

    [Service]
    Type=simple
    WorkingDirectory=/opt/rocketmq/current
    Environment=ROCKETMQ_HOME=/opt/rocketmq/current
    Environment=ROCKETMQ_LOG_HOME=/opt/rocketmq/logs
    Environment=NAMESRV_ADDR=127.0.0.1:9876
    ExecStart=/bin/bash /opt/rocketmq/current/bin/mqnamesrv
    ExecStop=/bin/bash /opt/rocketmq/current/bin/mqshutdown namesrv
    Restart=on-failure
    RestartSec=5
    LimitNOFILE=65536

    [Install]
    WantedBy=multi-user.target
    EOF

    cat > /etc/systemd/system/rocketmq-broker.service <<'EOF'
    [Unit]
    Description=Apache RocketMQ Broker
    After=network.target rocketmq-namesrv.service
    Requires=rocketmq-namesrv.service

    [Service]
    Type=simple
    WorkingDirectory=/opt/rocketmq/current
    Environment=ROCKETMQ_HOME=/opt/rocketmq/current
    Environment=ROCKETMQ_LOG_HOME=/opt/rocketmq/logs
    Environment=NAMESRV_ADDR=127.0.0.1:9876
    ExecStart=/bin/bash /opt/rocketmq/current/bin/mqbroker -n 127.0.0.1:9876 -c /opt/rocketmq/conf/broker.conf
    ExecStop=/bin/bash /opt/rocketmq/current/bin/mqshutdown broker
    Restart=on-failure
    RestartSec=5
    LimitNOFILE=65536

    [Install]
    WantedBy=multi-user.target
    EOF

    systemctl daemon-reload
    systemctl enable rocketmq-namesrv rocketmq-broker
    systemctl restart rocketmq-namesrv
    sleep 4
    systemctl restart rocketmq-broker
    sleep 20

    if systemctl is-active --quiet firewalld; then
      firewall-cmd --permanent --add-service=ssh || true
      firewall-cmd --permanent --add-port=22/tcp || true
      firewall-cmd --permanent --add-port=9876/tcp || true
      firewall-cmd --permanent --add-port=10911/tcp || true
      firewall-cmd --permanent --add-port=10909/tcp || true
      firewall-cmd --permanent --add-port=8081/tcp || true
      firewall-cmd --reload || true
    fi
    """
)


VERIFY_COMMANDS = {
    "rocketmq_home": "readlink -f /opt/rocketmq/current && ls -lh /opt/rocketmq/current/bin/mqbroker",
    "java": "cat /tmp/rocketmq-java-version.txt",
    "namesrv_status": "systemctl status rocketmq-namesrv --no-pager -l | sed -n '1,80p'",
    "broker_status": "systemctl status rocketmq-broker --no-pager -l | sed -n '1,100p'",
    "ports": "ss -lntp | egrep ':(9876|10911|10909|8081)\\b' || true",
    "broker_cluster": "cd /opt/rocketmq/current && NAMESRV_ADDR=127.0.0.1:9876 sh bin/mqadmin clusterList -n 127.0.0.1:9876",
    "topic_create": "cd /opt/rocketmq/current && NAMESRV_ADDR=127.0.0.1:9876 sh bin/mqadmin updateTopic -n 127.0.0.1:9876 -c DefaultCluster -t TopicTest",
    "producer_smoke": "cd /opt/rocketmq/current && NAMESRV_ADDR=127.0.0.1:9876 timeout 60 sh bin/tools.sh org.apache.rocketmq.example.quickstart.Producer | tail -n 20",
}


def main() -> int:
    client = connect()
    results: dict[str, dict[str, object]] = {}
    try:
        ensure_ok(client, INSTALL_SCRIPT, timeout=900)
        for name, command in VERIFY_COMMANDS.items():
            code, out, err = run(client, command, timeout=120)
            results[name] = {"exit_status": code, "stdout": out, "stderr": err}
    finally:
        client.close()

    json.dump(results, sys.stdout, ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
