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

This Space uses the Japanese community checkpoint from [Jmica/F5TTS](https://huggingface.co/Jmica/F5TTS), revision `6bed3f318d92e37b97164ece0e2f90153b09a4e5`. The Hugging Face repository metadata declares **CC-BY-NC-SA-4.0**, while the model README text says **CC-BY-NC-4.0**. Because those notices differ, treat the checkpoint under the more restrictive non-commercial/share-alike interpretation and verify the exact rights with the model publisher before redistribution or any commercial use. F5-TTS source code has a separate MIT license; that does not replace the model-weight or training-data terms.

The model README describes the Japanese checkpoint as a preliminary test model. It may sound natural on clean samples, but it is not a guaranteed production-grade model and cannot promise an exact identity match. Evaluate it with your own sample before relying on its quality.

Use only your own voice or a voice whose speaker has explicitly authorized cloning. Do not use this checkpoint commercially unless you have independently secured permission and verified all applicable model and dataset rights.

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
