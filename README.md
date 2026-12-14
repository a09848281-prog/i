---
title: Voice Clone Studio Japanese
emoji: 🎙️
colorFrom: blue
colorTo: indigo
sdk: gradio
python_version: "3.10"
---

# Voice Clone Studio — Japanese F5-TTS

Personal-use, consent-based Japanese reference-audio text-to-speech Space.

## Model and license

This Space uses the Japanese community checkpoint from [Jmica/F5TTS](https://huggingface.co/Jmica/F5TTS), revision `6bed3f318d92e37b97164ece0e2f90153b09a4e5`. The checkpoint repository currently declares **CC-BY-NC-SA-4.0** metadata. The model card describes the Japanese weights as preliminary/test quality. This is not an official production-grade Japanese voice model and cannot guarantee an exact identity match. The F5-TTS source code has a separate license; the checkpoint's license still applies.

Use only your own voice or a voice whose speaker has explicitly authorized cloning. Non-commercial personal use only unless you obtain additional rights.

## Hardware and free-use limits

Select **ZeroGPU** in Space settings. The checkpoint is approximately 5.4 GB, so first startup can take a long time and the Space needs sufficient disk/cache. ZeroGPU free accounts currently have a limited daily GPU quota of 5 minutes. It is not an unlimited free service.

## API

The Gradio API function is named `synthesize`. It accepts:
1. WAV reference audio
2. Exact transcript of the reference audio
3. Japanese target text
4. Speed (0.8–1.2)
5. Consent confirmation

The Android app uses the Gradio queue API and uploads the reference clip only when the user requests generation. Temporary Gradio files are configured for periodic cleanup, but this does not replace reading the host's privacy policy.

## Deployment

Create a new Gradio Space, choose ZeroGPU hardware, make it private for personal voice samples, and upload this branch's `README.md`, `app.py`, and `requirements.txt` to the Space.
