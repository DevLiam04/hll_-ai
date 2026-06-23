HLL frontend complete package

How to run:
1. Extract this folder anywhere.
2. Double-click start-nginx.bat.
3. Open http://127.0.0.1:5173 if the browser does not open automatically.
4. Double-click stop-nginx.bat when you want to stop it.

Notes:
- This package includes nginx and the built frontend only.
- Backend code is not included or changed.
- API requests under /api/ are proxied to http://127.0.0.1:8080.
- For login, chat, upload, and other API features, the backend must be running on port 8080.
