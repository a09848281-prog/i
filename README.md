---
title: Voice Clone Studio Japanese
emoji: 🎙️
colorFrom: blue
colorTo: indigo
sdk: gradio
python_version: "3.12"
---

# Voice Clone Studio — Qwen3-TTS Japanese

Private-by-default, consent-based Japanese voice-reference text-to-speech Space.

## Model selection

This Space uses the official `Qwen/Qwen3-TTS-12Hz-1.7B-Base` model. Qwen documents the Base model as supporting 3-second rapid voice cloning and Japanese among its ten supported languages. Its Hugging Face model card declares Apache-2.0. This is the stronger candidate selected for this app compared with the preliminary Japanese F5-TTS community checkpoint previously considered. Actual similarity and pronunciation still depend on sample quality and have not yet been measured on your voice.

The 1.7B weights are approximately 4.54 GB. The tokenizer assets are downloaded automatically. First startup may take several minutes.

## Runtime

The Space follows the official Qwen3-TTS ZeroGPU demo runtime: Python 3.12, PyTorch 2.8.0, Transformers 4.57.3, Accelerate 1.12.0, and SDPA attention. Only the 1.7B Base model is loaded; the larger demo's VoiceDesign and CustomVoice models are intentionally omitted to reduce memory use.

Select **ZeroGPU** hardware in Space settings. A free ZeroGPU account has a small daily GPU quota (currently documented as 5 GPU minutes per day). Hosting your own free ZeroGPU Space also requires a verified email and an account older than 30 days in good standing. Requests may queue, the Space may sleep, and no unlimited free inference is promised. This is suitable for personal trials, not guaranteed continuous production.

## API used by the Android app

The Gradio API function is named `synthesize` and accepts:
1. WAV reference audio
2. Exact transcript of that reference audio
3. Japanese target text
4. Speed (0.8–1.2)
5. Consent confirmation

The service extracts the reference prompt once per request and reuses it for each short text chunk. The Android app uploads the selected voice sample only when the user presses Generate and downloads the resulting WAV.

## Deploy the Space

1. Create a Hugging Face account and a new **Gradio Space**.
2. Select **ZeroGPU** hardware and set visibility to **Private** so personal voice samples are not exposed.
3. Copy this branch's root `README.md`, `app.py`, and `requirements.txt` into the new Space.
4. Wait for the build and first model download. Confirm the Space shows Running.
5. Create a Hugging Face access token with read access to the private Space. Never commit it to GitHub or paste it into a public issue.
6. In the Android app, open **接続設定**, enter the Space page URL (`https://huggingface.co/spaces/OWNER/SPACE`) or its API host (`https://OWNER-SPACE.hf.space`), then save the read token.

## Recording guidance

- Record a clean, natural 8–12 second sample in a quiet room.
- Use only one speaker. Avoid music, echo and background noise.
- Speak naturally and clearly; do not whisper or shout.
- Enter an accurate transcript that matches the recording.
- The Android app records 16 kHz mono PCM WAV. Imported voice references must be WAV; 3–30 seconds are accepted by the Space.
- Profiles and generated WAV files are stored in app-private storage. Export generated audio from the app when needed.

## Privacy and consent

Only register your own voice or a voice whose speaker has explicitly authorized this use. Consent is confirmed before a profile is saved and again before each cloud generation. The selected reference clip and text are sent to the configured Space only when the user presses Generate. Gradio temporary files are periodically cleaned, but this is not a guarantee of immediate deletion; review the hosting provider's privacy policy and keep the Space private.

The model does not permanently fine-tune itself on the reference sample. Voice identity is conditioned from the saved reference clip on each generation.

## Current scope and limitations

- Japanese zero-shot voice cloning using Qwen3-TTS 1.7B Base.
- Multiple saved local voice profiles.
- Text generation, speed adjustment, playback, WAV export and share.
- WAV output only.
- Base voice-cloning inference does not expose the CustomVoice model's natural-language emotion instruction control. Emotion sliders are therefore not advertised in this version.
- Model inference and user audio have not yet been tested on your deployed private Space.
