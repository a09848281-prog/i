# Voice Clone Studio

Android-first Japanese voice-reference TTS app. The Android app records/imports and stores voice-reference profiles locally, uploads the selected reference clip only when the user presses Generate, then downloads generated WAV audio back to the device.

## Git branches

- `voice-clone-studio`: Android app source and APK build workflow.
- `voice-clone-space`: Hugging Face Space root files (`README.md`, `app.py`, `requirements.txt`) for the AI backend.

## Japanese voice engine

The Space uses the official `Qwen/Qwen3-TTS-12Hz-1.7B-Base` model. Qwen documents the Base model as supporting rapid 3-second voice cloning and Japanese among its ten supported languages. The model repository declares Apache-2.0. The 1.7B model is approximately 4.54 GB. This is a strong multilingual open model candidate, but actual voice similarity and pronunciation have not yet been tested with your recording, and exact identity matching cannot be guaranteed.

This first version stores voice reference clips and their transcripts on the phone. It does not fine-tune or permanently train a separate speaker model. At each generation, the selected recording is used to build a reference prompt and condition the model. The reference prompt is reused for all text chunks within that generation request.

## Free cloud limits

The included deployment target is Hugging Face Spaces ZeroGPU. Free accounts currently receive 5 GPU minutes per day. Hosting your own free ZeroGPU Space also requires a verified email and an account older than 30 days in good standing. Requests can queue or the Space can be unavailable. This is suitable for personal testing, not unlimited production. Google Colab is not used as an always-on public API host.

## Set up the Space once

1. Create a Hugging Face account and a new **Gradio Space**.
2. Select **ZeroGPU** hardware and set the Space visibility to **Private** for personal voice samples.
3. Open the `voice-clone-space` branch in this GitHub repository and copy its root `README.md`, `app.py`, and `requirements.txt` into the new Space.
4. Wait for the Space build and initial model download to finish. The Space page should show the app as Running.
5. Create a Hugging Face access token with read access to your private Space. Never paste it into GitHub, commit it, or share it in screenshots.
6. In the Android app, open **接続設定**, enter the Space page URL (`https://huggingface.co/spaces/OWNER/SPACE`) or its API host (`https://OWNER-SPACE.hf.space`), then save the read token.

The Android app accepts both URL forms and stores the token encrypted with Android Keystore-backed AES-GCM.

## Build the APK

GitHub Actions builds the debug APK when files under `voice-clone/` or the workflow change on branch `voice-clone-studio`.

1. Open this repository's **Actions** tab.
2. Choose the latest **Voice Clone Studio Android CI** run.
3. Wait for the workflow to finish successfully.
4. Download the `voice-clone-studio-debug` artifact and extract the APK.

Build settings: JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, compile SDK 35, minimum Android 8.0 (API 26).

## Recording guidance

- Aim for a clean, natural 8–12 second sample in a quiet room.
- The recorder stops at 30 seconds; the Space accepts reference clips from 3 to 30 seconds.
- Use one speaker, avoid music and background noise, and speak naturally.
- Enter an exact transcript of the audio. Transcript mismatch can noticeably reduce pronunciation and voice similarity.
- Imported reference audio must be WAV; app recordings are saved as 16 kHz mono PCM WAV.
- Generated output is saved in app-private storage. Use **WAV保存** to export it to Downloads or another folder.

## Privacy and safety

Only register your own voice or a voice whose speaker has explicitly authorized this use. The app asks for confirmation before saving a voice profile, and the Space checks consent again before generation. Reference clips and the entered text are sent to the configured Space only after the user presses Generate. The Space configures temporary file cleanup, but this is not a guarantee of immediate deletion; review the hosting provider's privacy policy and keep the Space private.

Voice reference audio and generated audio are not committed to Git. The read token is encrypted on the Android device.

## Current scope and limitations

- Japanese zero-shot voice cloning using Qwen3-TTS 1.7B Base.
- Multiple saved local voice profiles and saved-sample preview.
- WAV generation, playback, export/share and speed control (0.8x–1.2x).
- Dedicated emotion instruction controls are not exposed by the Base voice-cloning API in this version.
- No offline high-quality generation, permanent voice fine-tuning or MP3 encoder yet.
- The Qwen3 Base model's multilingual support is documented by its publisher; real-world similarity still needs to be evaluated with your own sample and deployed Space.
