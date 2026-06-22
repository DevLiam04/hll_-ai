# HLL AI Deployment Guide

## Access URL

- Frontend: `http://39.104.85.194:5173`

## Runtime Layout

- Frontend static site: `D:\spring-ai-nginx\spring-ai-nginx`
- Backend jar: `D:\temp\HLL-ai\target\HLL-ai-0.0.1-SNAPSHOT.jar`
- Backend Java: `C:\Program Files\Java\jdk-23\bin\java.exe`

## Management Commands

- Start backend:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\start-backend.ps1`
- Stop backend:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\stop-backend.ps1`
- Backend status:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\status-backend.ps1`
- Start frontend:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\start-frontend.ps1`
- Stop frontend:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\stop-frontend.ps1`
- Frontend status:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\status-frontend.ps1`
- Re-deploy all:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\deploy-all.ps1`

## Logs

- Backend stdout: `D:\temp\HLL-ai\spring-boot-8080.out.log`
- Backend stderr: `D:\temp\HLL-ai\spring-boot-8080.err.log`
- Frontend nginx logs:
  `D:\spring-ai-nginx\spring-ai-nginx\logs`

## Auto Start

- Scheduled task name: `HLL-AI-Deploy`
- Trigger: user logon
- Register:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\register-autostart.ps1`
- Remove:
  `powershell.exe -NoProfile -ExecutionPolicy Bypass -File D:\temp\HLL-ai\scripts\unregister-autostart.ps1`

## Important Note

- Do not start the backend from IDEA while the deployed backend is already running on port `8080`.
- If you need IDEA debugging, stop the deployed backend first.
