import http from "node:http";
import fs from "node:fs";
import path from "node:path";

const host = "0.0.0.0";
const port = 5173;
const webRoot = "D:\\spring-ai-nginx\\spring-ai-nginx\\html";
const backend = new URL("http://127.0.0.1:8080");
const logFile = "D:\\temp\\HLL-ai\\frontend-5173.log";

function log(message) {
  fs.appendFileSync(logFile, `[${new Date().toISOString()}] ${message}\n`);
}

process.on("uncaughtException", (error) => {
  log(`uncaughtException: ${error.stack || error.message}`);
});

process.on("unhandledRejection", (error) => {
  log(`unhandledRejection: ${error?.stack || error}`);
});

const mimeTypes = {
  ".html": "text/html; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".ico": "image/x-icon",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".svg": "image/svg+xml",
  ".wasm": "application/wasm",
  ".map": "application/json; charset=utf-8",
};

function send(res, status, body, headers = {}) {
  res.writeHead(status, headers);
  res.end(body);
}

function safeFilePath(urlPath) {
  const decoded = decodeURIComponent(urlPath.split("?")[0]);
  const normalized = path.normalize(decoded).replace(/^([/\\])+/, "");
  const candidate = path.join(webRoot, normalized);
  const root = path.resolve(webRoot);
  const resolved = path.resolve(candidate);
  return resolved.startsWith(root) ? resolved : null;
}

function serveStatic(req, res) {
  let filePath = safeFilePath(req.url || "/");
  if (!filePath) {
    send(res, 403, "Forbidden");
    return;
  }
  if (fs.existsSync(filePath) && fs.statSync(filePath).isDirectory()) {
    filePath = path.join(filePath, "index.html");
  }
  if (!fs.existsSync(filePath)) {
    filePath = path.join(webRoot, "index.html");
  }
  const ext = path.extname(filePath).toLowerCase();
  const headers = {
    "Content-Type": mimeTypes[ext] || "application/octet-stream",
  };
  fs.createReadStream(filePath)
    .on("error", () => send(res, 500, "Internal Server Error"))
    .pipe(res.writeHead(200, headers));
}

function proxyApi(req, res) {
  const targetPath = (req.url || "").replace(/^\/api\/?/, "/");
  const target = new URL(targetPath, backend);
  const proxyReq = http.request(
    target,
    {
      method: req.method,
      headers: {
        ...req.headers,
        host: backend.host,
      },
    },
    (proxyRes) => {
      res.writeHead(proxyRes.statusCode || 502, proxyRes.headers);
      proxyRes.pipe(res);
    },
  );
  proxyReq.on("error", () => send(res, 502, "Bad Gateway"));
  req.pipe(proxyReq);
}

const server = http.createServer((req, res) => {
  if ((req.url || "").startsWith("/api")) {
    proxyApi(req, res);
    return;
  }
  serveStatic(req, res);
});

server.listen(port, host, () => {
  const message = `HLL-ai frontend serving ${webRoot} at http://39.104.85.194:${port}`;
  console.log(message);
  log(message);
});
