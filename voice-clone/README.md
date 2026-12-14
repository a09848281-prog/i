# Voice Clone Studio

Android-first Japanese voice-reference TTS app. The Android app records/imports and stores voice-reference profiles locally, uploads the selected reference clip only when the user presses Generate, then downloads generated WAV audio back to the device.

## Git branches

- `voice-clone-studio`: Android app source and APK build workflow.
- `voice-clone-space`: Hugging Face Space root files (`README.md`, `app.py`, `requirements.txt`) for the AI backend.

## Japanese voice engine and model license

The Space uses F5-TTS with the Japanese community checkpoint `Jmica/F5TTS`, pinned to revision `6bed3f318d92e37b97164ece0e2f90153b09a4e5`. The checkpoint is about 5.4 GB. There is a license-notice discrepancy: the Hugging Face repository metadata says `CC-BY-NC-SA-4.0`, while its README text says `CC-BY-NC-4.0`. Treat the weights under the more restrictive non-commercial/share-alike interpretation and verify rights with the publisher before redistribution or any commercial use. The F5-TTS source code has a separate MIT license; it does not replace the weights' conditions.

The checkpoint card describes the Japanese model as a preliminary test model, not a guaranteed production-grade model. Voice similarity depends on clean reference audio and exact transcription, and an exact identity match cannot be promised.

This first version stores voice reference clips and their transcripts on the phone. It does not fine-tune or create a separately trained speaker model. At each generation, the selected recording and the target text are passed to F5-TTS as reference conditioning.

## Free cloud limits

The included deployment target is Hugging Face Spaces ZeroGPU. Free accounts currently receive 5 GPU minutes per day; requests can queue or the Space can be unavailable. This is suitable for evaluation and light personal use, not unlimited production. First startup can be slow because the Japanese checkpoint is large. Google Colab is not used as an always-on public API host.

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
- Use one speaker, avoid music and background noise, and speak naturally.
- Enter an exact transcript of the audio. Transcript mismatch can noticeably reduce pronunciation and voice similarity.
- Imported reference audio must be WAV; app recordings are saved as 16 kHz mono PCM WAV.
- Generated output is saved in app-private storage. Use **WAV保存** to export it to Downloads or another folder.

## Privacy and safety

Only register your own voice or a voice whose speaker has explicitly authorized this use. The app asks for confirmation before saving a voice profile, and the Space checks consent again before generation. Reference clips and the entered text are sent to the configured Space only after the user presses Generate. The Space configures temporary file cleanup, but this is not a guarantee of instant deletion; review the provider's privacy policy and keep the Space private.

Voice reference audio and generated audio are not committed to Git. The read token is encrypted on the Android device.

## Current scope / known limitations

- Japanese reference-conditioned zero-shot TTS (no speaker fine-tuning or permanent cloud model training).
- WAV output in this release.
- Speed control (0.8x–1.2x) is included.
- Dedicated emotion controls, model training, multi-paragraph chunking, and high-quality offline inference are not included yet.
- The current Japanese community checkpoint is preliminary; compare multiple clean samples before judging quality.
