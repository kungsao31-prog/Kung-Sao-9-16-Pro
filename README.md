# Kung Sao 9:16 Pro

Android starter app and Node.js API for Khmer video translation.

## Current status

- Android: Kotlin + Jetpack Compose starter UI, video picker and 9:16 preview.
- Backend: text translation endpoint and asynchronous video-job endpoint.
- Video analysis returns Khmer-translated dialogue segments with timestamps and speaker/gender labels.
- The current job worker generates Khmer TTS for returned dialogue segments, mixes generated speech with reduced original audio, and exports a downloadable MP4.
- A configurable rectangular blur can be applied during MP4 rendering.
- Automatic OCR-based text detection/replacement, subtitle burn-in, and true multi-chunk analysis are not implemented yet. The current worker analyzes the uploaded video as one job.

## Backend setup

The backend files (`server.js`, `package.json`, and `.env.example`) are in the repository root. Do not run `cd backend`.

Requirements: Node.js 20 or newer.

1. Run `npm install`.
2. Copy `.env.example` to `.env`.
3. Add at least one Gemini API key as `GEMINI_API_KEY_1`. Optional additional keys: `GEMINI_API_KEY_2` through `GEMINI_API_KEY_5`.
4. Run `npm start`.
5. Open `/api/health` to check the service.

Optional environment variable: `GEMINI_MODEL` (default: `gemini-2.5-flash`).

Keep API keys on the server. Never put them in the Android app or commit the real `.env` file.

## API

### Health

`GET /api/health`

### Text translation

`POST /api/translate`

JSON body:

```json
{
  "text": "你好",
  "sourceLanguage": "Chinese"
}
```

Returns a `translated` Khmer text field.

### Video analysis

`POST /api/video/jobs`

Send multipart form data with the video in the `video` field. The endpoint returns HTTP 202 and a `jobId`. Poll `GET /api/video/jobs/:id` until `status` is `completed` or `failed`. A completed job returns transcript `result`, `downloadUrl`, and `progress: 100`. Download the MP4 from the returned `downloadUrl`. Optional multipart fields include `blur` (JSON: `mode`, `x`, `y`, `w`, `h`, `amt`); when `mode` is `off`, no blur is applied.

The current upload limit is 200 MB per video. Processing depends on Gemini API availability, quotas and supported video formats.

## Build the Android APK

Open the repository in Android Studio, allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The debug APK is normally generated at `app/build/outputs/apk/debug/`.

## Roadmap

1. Add OCR-based Chinese/English/Thai/Vietnamese text detection and masking.
2. Add subtitle burn-in and selectable 9:16 crop/fit rendering.
3. Implement real chunk-by-chunk analysis for long videos.
4. Add persistent job storage and durable output-file hosting; current job records and files are temporary to the server instance.
5. Add integration tests for upload, TTS, audio mixing, blur, and MP4 download.

A successful backend health check or video analysis does not mean the final dubbing features are complete.
