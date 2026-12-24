# Kung Sao 9:16 Pro

Khmer video translation and dubbing Android app with a Node.js / FFmpeg backend.

## Current backend capabilities

- Gemini video analysis and Khmer dialogue translation with timestamps and speaker gender.
- Khmer neural speech generation using Piseth (male) and Sreymom (female) voices.
- Mixes Khmer speech with original video audio (original audio currently set to 16%).
- Exports portrait **1080 × 1920 (9:16) MP4** using FFmpeg H.264/AAC.
- Creates a Khmer SRT subtitle file and exposes a separate download endpoint.
- Asynchronous job status and MP4 download endpoints.
- Supports up to six Gemini API key slots configured on the server.

## Important limitations

This is an incremental implementation, not yet the complete feature set originally requested. Automatic OCR/text-region blur, draggable blur editing, logo/title overlays, uploaded SRT import/burn-in, human voice-cover recording/mixing, 60-second chunk processing, pause/resume, durable job storage and Android SRT-download UI are not implemented yet. Android currently downloads the completed MP4 through the system Download Manager. The backend job store is in memory, and Render instances with ephemeral storage/restarts can interrupt jobs or remove output files.

The 9:16 export currently center-crops to fill the frame. This can cut off content near the sides or top/bottom; a fit-with-background option is not implemented yet.

## Backend setup

Requirements: Node.js 20 or newer.

1. Run `npm install`.
2. Copy `.env.example` to `.env`.
3. Add Gemini keys as `GEMINI_API_KEY_1` through `GEMINI_API_KEY_6`. At least one key is required.
4. Run `npm start`.
5. Check `/api/health`.

Optional: `GEMINI_MODEL` (default `gemini-2.5-flash`).

**Security:** keep real Gemini API keys in Render environment variables or the server's private `.env`. Never put keys in the Android app or commit them to GitHub.

## API

- `GET /api/health` — backend status and output profile.
- `POST /api/translate` — translate text into Khmer.
- `POST /api/video/jobs` — upload a video as multipart field `video`; returns a job ID.
- `GET /api/video/jobs/:id` — poll job status and result.
- `GET /api/video/jobs/:id/download` — download the rendered MP4.
- `GET /api/video/jobs/:id/subtitles` — download the generated Khmer SRT.

Upload limit: 200 MB. Processing depends on Gemini availability/quota and Render service limits.

## Android APK

Open the repository in Android Studio, sync Gradle, then select **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The debug APK is normally at `app/build/outputs/apk/debug/`.

The Android app currently uploads a selected video, polls the backend job and downloads the completed MP4 to Downloads. Additional editor controls and workflows remain on the roadmap.
