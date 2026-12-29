
import express from 'express';
import cors from 'cors';
import multer from 'multer';
import 'dotenv/config';
import { GoogleGenAI } from '@google/genai';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { randomUUID } from 'node:crypto';
import { spawn } from 'node:child_process';
import { EdgeTTS } from 'node-edge-tts';
import ffmpegPath from 'ffmpeg-static';

const app = express();
app.use(cors());
app.use(express.json({ limit: '2mb' }));

const PORT = Number(process.env.PORT || 3000);
const MODEL = process.env.GEMINI_MODEL || 'gemini-2.5-flash';

const keys = [
  process.env.GEMINI_API_KEY_1,
  process.env.GEMINI_API_KEY_2,
  process.env.GEMINI_API_KEY_3,
  process.env.GEMINI_API_KEY_4,
  process.env.GEMINI_API_KEY_5,
  process.env.GEMINI_API_KEY_6
].filter(Boolean);

let keyCursor = 0;

const jobs = new Map();
const uploadDir = path.join(os.tmpdir(), 'kung-sao-uploads');
fs.mkdirSync(uploadDir, { recursive: true });

const upload = multer({
  dest: uploadDir,
  limits: {
    fileSize: 200 * 1024 * 1024,
    files: 1
  },
  fileFilter: (_req, file, cb) => {
    if (file.mimetype.startsWith('video/')) {
      cb(null, true);
    } else {
      cb(new Error('Please upload a video file'));
    }
  }
});

function getAI() {
  if (!keys.length) throw new Error('Gemini API keys not configured');
  const key = keys[keyCursor % keys.length];
  keyCursor++;
  return new GoogleGenAI({ apiKey: key });
}


function runFFmpeg(args) {
  return new Promise((resolve, reject) => {
    const child = spawn(ffmpegPath, args, { stdio: ['ignore', 'ignore', 'pipe'] });
    let stderr = '';
    child.stderr.on('data', chunk => { stderr += chunk.toString(); if (stderr.length > 10000) stderr = stderr.slice(-10000); });
    child.on('error', reject);
    child.on('close', code => code === 0 ? resolve() : reject(new Error(`FFmpeg failed (${code}): ${stderr.slice(-2000)}`)));
  });
}

function normalizeKhmerText(value) {
  return String(value ?? '')
    .normalize('NFC')
    .replace(/[\\u200B-\\u200F\\uFEFF]/g, '')
    .replace(/\\r?\\n/g, ' ')
    .replace(/[ \\t]+/g, ' ')
    .trim();
}

function srtTime(seconds) {
  const ms = Math.max(0, Math.round(Number(seconds || 0) * 1000));
  const hh = String(Math.floor(ms / 3600000)).padStart(2, '0');
  const mm = String(Math.floor((ms % 3600000) / 60000)).padStart(2, '0');
  const ss = String(Math.floor((ms % 60000) / 1000)).padStart(2, '0');
  const mmm = String(ms % 1000).padStart(3, '0');
  return `${hh}:${mm}:${ss},${mmm}`;
}

async function createDubbedMp4(inputPath, segments, jobDir) {
  const usable = (Array.isArray(segments) ? segments : []).filter(s =>
    typeof s.khmer === 'string' && s.khmer.trim() && Number.isFinite(Number(s.start)) && Number(s.start) >= 0
  ).slice(0, 100);
  if (!usable.length) throw new Error('No Khmer dialogue segments available for dubbing');
  const audios = [];
  for (let i = 0; i < usable.length; i++) {
    const segment = usable[i];
    const female = String(segment.gender || '').toLowerCase() === 'female';
    const tts = new EdgeTTS({
      voice: female ? 'km-KH-SreymomNeural' : 'km-KH-PisethNeural',
      lang: 'km-KH',
      outputFormat: 'audio-24khz-48kbitrate-mono-mp3',
      timeout: 60000
    });
    const audioPath = path.join(jobDir, `voice-${i}.mp3`);
    await tts.ttsPromise(segment.khmer.trim(), audioPath);
    if (!fs.existsSync(audioPath) || fs.statSync(audioPath).size < 100) {
      throw new Error(`Khmer TTS returned empty audio for dialogue ${i + 1}`);
    }
    audios.push({ path: audioPath, start: Number(segment.start) });
  }
  const outputPath = path.join(jobDir, 'Kung-Sao-Khmer-Dubbed-1080x1920.mp4');
  const srtPath = path.join(jobDir, 'Kung-Sao-Khmer-Subtitles.srt');
  const srt = usable.map((segment, index) => {
    const start = Math.max(0, Number(segment.start) || 0);
    const end = Math.max(start + 0.8, Number(segment.end) || start + 3);
    const khmerLine = String(segment.khmer).normalize('NFC').replace(/\r?\n/g, ' ').replace(/[ \t]+/g, ' ').trim();
    return [String(index + 1), srtTime(start) + ' --> ' + srtTime(end), khmerLine].join('\n');
  }).join('\n\n');
  fs.writeFileSync(srtPath, srt + '\n', 'utf8');
  const args = ['-y', '-i', inputPath];
  audios.forEach(a => args.push('-i', a.path));
  const filters = ['[0:a]volume=0.16[original]'];
  const labels = ['[original]'];
  audios.forEach((a, i) => {
    const ms = Math.round(a.start * 1000);
    filters.push(`[${i + 1}:a]adelay=${ms}|${ms}[voice${i}]`);
    labels.push(`[voice${i}]`);
  });
  filters.push(`${labels.join('')}amix=inputs=${labels.length}:duration=first:dropout_transition=0,alimiter=limit=0.95[aout]`);
  args.push('-filter_complex', filters.join(';'), '-map', '0:v:0', '-map', '[aout]',
    '-vf', 'scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,setsar=1',
    '-r', '30', '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '23',
    '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '192k', '-shortest',
    '-movflags', '+faststart', outputPath);
  await runFFmpeg(args);
  return { mp4Path: outputPath, srtPath };
}

async function analyzeVideo(filePath, mimeType) {
  let lastError;

  for (let attempt = 0; attempt < keys.length; attempt++) {
    let uploaded;
    let ai;

    try {
      ai = getAI();

      uploaded = await ai.files.upload({
        file: filePath,
        config: { mimeType }
      });

      const processingStartedAt = Date.now();
      while (uploaded.state?.toString() !== 'ACTIVE') {
        if (uploaded.state?.toString() === 'FAILED') {
          throw new Error('Gemini video processing failed');
        }
        if (Date.now() - processingStartedAt > 10 * 60 * 1000) {
          throw new Error('Gemini video processing timed out after 10 minutes');
        }

        await new Promise(resolve => setTimeout(resolve, 5000));

        uploaded = await ai.files.get({
          name: uploaded.name
        });
      }

      const result = await ai.models.generateContent({
        model: MODEL,
        contents: [
          {
            fileData: {
              fileUri: uploaded.uri,
              mimeType: uploaded.mimeType
            }
          },
          {
            text: `
Analyze the audio dialogue carefully and create accurate, complete Khmer subtitles for every clearly audible spoken line.

STRICT TRANSCRIPTION AND KHMER PROOFREADING:
- Listen to the audio dialogue, not the on-screen text. Transcribe every clearly audible spoken phrase before translating it.
- Translate the FULL meaning of each spoken phrase into natural, complete conversational Khmer. Do not summarize, shorten, omit small words, or replace a full sentence with a short caption.
- Preserve names, numbers, negation, questions, and the speaker's intended meaning. Do not add words that were not spoken.
- Write standard Khmer Unicode. Check every Khmer word before returning it: include the correct consonant, dependent vowel, independent vowel, subscripts, diacritics, and final consonant wherever required. Never drop a vowel or diacritic. Do not output broken syllables, Latin transliteration, or phonetic approximations.
- Keep each complete Khmer word intact. Do not split words between segments. Use natural phrase boundaries and punctuation.
- After drafting each translation, proofread it once more for missing Khmer vowels/marks and grammar. If uncertain about a source word, do not invent it; translate only the clearly audible meaning.
- Set start/end timestamps to the actual spoken phrase boundaries. Keep segments chronological and non-overlapping unless two speakers genuinely overlap.
- Preserve speaker identity and distinguish male/female speakers where possible.
- Keep the Khmer text concise enough to speak naturally in the same time window, but never remove meaningful words just to make it shorter.

Return ONLY valid JSON:
{
  "title": "Khmer video title",
  "language": "detected source language",
  "segments": [
    {
      "start": 0,
      "end": 3,
      "speaker": "speaker_1",
      "gender": "male",
      "original": "original dialogue",
      "khmer": "Khmer translation"
    }
  ]
}

Use timestamps in seconds.
Do not invent dialogue if speech is unclear.
`
          }
        ]
      });

      const text = result.text || '';
      const clean = text.replace(/```json|```/g, '').trim();
      const jsonStart = clean.indexOf('{');
      const jsonEnd = clean.lastIndexOf('}');
      if (jsonStart < 0 || jsonEnd <= jsonStart) throw new Error('Gemini did not return valid JSON');
      const parsed = JSON.parse(clean.slice(jsonStart, jsonEnd + 1));

      if (!Array.isArray(parsed.segments)) {
        throw new Error('Invalid subtitle segments');
      }
      parsed.segments = parsed.segments
        .filter(segment => segment && typeof segment.khmer === 'string' && segment.khmer.trim())
        .map(segment => ({ ...segment, start: Math.max(0, Number(segment.start) || 0), end: Math.max((Number(segment.start) || 0) + 0.8, Number(segment.end) || (Number(segment.start) || 0) + 3), khmer: segment.khmer.normalize('NFC').replace(/\s+/g, ' ').trim() }))
        .sort((a, b) => a.start - b.start);
      if (!parsed.segments.length) throw new Error('Gemini returned no readable Khmer dialogue');
      return parsed;

    } catch (error) {
      lastError = error.message;
    } finally {
      if (uploaded?.name && ai) {
        try {
          await ai.files.delete({ name: uploaded.name });
        } catch (cleanupError) {
          console.warn('Gemini temporary file cleanup failed:', cleanupError.message);
        }
      }
    }
  }

  throw new Error(lastError || 'Video analysis failed');
}

app.get('/', (_req, res) => {
  res.send('Kung Sao 9:16 Pro backend is running');
});

app.get('/api/health', (_req, res) => {
  res.json({
    ok: true,
    service: 'kung-sao-pro-backend',
    geminiKeysConfigured: keys.length,
    videoUpload: true,
    videoAnalysis: true,
    output: { width: 1080, height: 1920, aspectRatio: '9:16', format: 'mp4' },
    subtitleExport: true,
    model: MODEL
  });
});

// Existing text translation
app.post('/api/translate', async (req, res) => {
  const { text, sourceLanguage = 'auto' } = req.body ?? {};

  if (!text || typeof text !== 'string') {
    return res.status(400).json({ error: 'text is required' });
  }

  if (!keys.length) {
    return res.status(503).json({
      error: 'No Gemini API keys configured'
    });
  }

  try {
    const ai = getAI();
    const result = await ai.models.generateContent({
      model: MODEL,
      contents: `Translate ${sourceLanguage} into natural Khmer. Return only the translation:\n${text}`
    });

    res.json({ translated: result.text?.trim() || '' });
  } catch (error) {
    res.status(502).json({ error: error.message });
  }
});

// Upload and analyze video
app.post('/api/video/jobs', (req, res, next) => {
  if (!keys.length) {
    return res.status(503).json({ error: 'No Gemini API keys configured on the backend' });
  }
  next();
}, upload.single('video'), async (req, res) => {
  if (!req.file) {
    return res.status(400).json({
      error: 'Video file is required. Use multipart field: video'
    });
  }

  const jobId = randomUUID();

  jobs.set(jobId, {
    id: jobId,
    status: 'processing',
    progress: 5,
    createdAt: Date.now()
  });

  res.status(202).json({
    jobId,
    status: 'processing',
    message: 'Video uploaded successfully'
  });

  const job = jobs.get(jobId);

  try {
    job.progress = 15;

    const result = await analyzeVideo(
      req.file.path,
      req.file.mimetype
    );

    job.result = result;
    job.progress = 50;
    const jobDir = path.join(uploadDir, jobId);
    fs.mkdirSync(jobDir, { recursive: true });
    const rendered = await createDubbedMp4(req.file.path, result.segments, jobDir);
    job.outputPath = rendered.mp4Path;
    job.srtPath = rendered.srtPath;
    job.downloadUrl = `/api/video/jobs/${jobId}/download`;
    job.subtitleDownloadUrl = `/api/video/jobs/${jobId}/subtitles`;
    job.status = 'completed';
    job.progress = 100;

  } catch (error) {
    job.status = 'failed';
    job.error = error.message;
    console.error('Video job failed:', error);
  } finally {
    try {
      fs.unlinkSync(req.file.path);
    } catch {}
  }
});

// Check processing progress
app.get('/api/video/jobs/:id', (req, res) => {
  const job = jobs.get(req.params.id);

  if (!job) {
    return res.status(404).json({ error: 'Job not found' });
  }

  res.json({
    jobId: job.id,
    status: job.status,
    progress: job.progress,
    error: job.error || null,
    result: job.status === 'completed' ? job.result : null,
    downloadUrl: job.status === 'completed' ? job.downloadUrl : null,
    subtitleDownloadUrl: job.status === 'completed' ? job.subtitleDownloadUrl : null
  });
});

app.get('/api/video/jobs/:id/subtitles', (req, res) => {
  const job = jobs.get(req.params.id);
  if (!job || job.status !== 'completed' || !job.srtPath || !fs.existsSync(job.srtPath)) {
    return res.status(404).json({ error: 'Khmer SRT subtitles are not ready or have expired' });
  }
  res.download(job.srtPath, 'Kung-Sao-Khmer-Subtitles.srt');
});

app.get('/api/video/jobs/:id/download', (req, res) => {
  const job = jobs.get(req.params.id);
  if (!job || job.status !== 'completed' || !job.outputPath || !fs.existsSync(job.outputPath)) {
    return res.status(404).json({ error: 'Dubbed MP4 is not ready or has expired' });
  }
  res.download(job.outputPath, 'Kung-Sao-Khmer-Dubbed.mp4');
});

// Remove old jobs from memory
setInterval(() => {
  const cutoff = Date.now() - 12 * 60 * 60 * 1000;

  for (const [id, job] of jobs) {
    if (job.createdAt < cutoff) jobs.delete(id);
  }
}, 60 * 60 * 1000).unref();

app.use((error, _req, res, _next) => {
  res.status(error.status || 500).json({
    error: error.message || 'Server error'
  });
});

const HOST = '0.0.0.0';
const server = app.listen(PORT, HOST, () => {
  const address = server.address();
  console.log(`Kung Sao Pro backend READY at http://${HOST}:${address.port}`);
  console.log(`Render PORT detected: ${process.env.PORT ? 'yes' : 'no'}; bound host: ${HOST}`);
});
server.on('error', error => {
  console.error('HTTP server failed to bind:', error);
  process.exit(1);
});
