import hashlib
import os
import re
import tempfile
from pathlib import Path

import gradio as gr
import librosa
import numpy as np
import soundfile as sf
import spaces
import torch
from qwen_tts import Qwen3TTSModel

MODEL_ID = "Qwen/Qwen3-TTS-12Hz-1.7B-Base"

# One Base model only: it supports Japanese zero-shot voice cloning.
# Load at module scope following the official Qwen ZeroGPU Space example.
tts = Qwen3TTSModel.from_pretrained(
    MODEL_ID,
    device_map="cuda",
    dtype=torch.bfloat16,
    attn_implementation="sdpa",
)


def split_japanese_text(text: str, max_chars: int = 90) -> list[str]:
    """Split Japanese text into short, sentence-aware chunks."""
    remaining = re.sub(r"\s+", " ", text).strip()
    chunks: list[str] = []
    while len(remaining) > max_chars:
        cut = max_chars
        # Prefer a Japanese/Latin punctuation boundary near the end.
        for punctuation in ("。", "！", "？", "!", "?", "、", "，", ",", " "):
            position = remaining.rfind(punctuation, 0, max_chars + 1)
            if position >= max_chars // 2:
                cut = position + 1
                break
        chunks.append(remaining[:cut].strip())
        remaining = remaining[cut:].strip()
    if remaining:
        chunks.append(remaining)
    return [chunk for chunk in chunks if chunk]


def validate_audio(path: str) -> None:
    if not path or not Path(path).is_file():
        raise gr.Error("参照音声ファイルを選択してください。")
    try:
        details = sf.info(path)
    except Exception as exc:
        raise gr.Error("参照音声を読み取れません。WAV形式を確認してください。") from exc
    if details.duration < 3:
        raise gr.Error("参照音声は3秒以上にしてください。")
    if details.duration > 30:
        raise gr.Error("参照音声は30秒以内にしてください。")
    if details.channels > 2:
        raise gr.Error("音声チャンネル数が多すぎます。")
    if details.samplerate < 8000 or details.samplerate > 96000:
        raise gr.Error("対応していないサンプルレートです。")


@spaces.GPU(duration=120)
def synthesize(reference_audio, reference_text, target_text, speed, consent, progress=gr.Progress()):
    if not consent:
        raise gr.Error("声の本人、または権利者の明確な許可を確認してください。")
    if not reference_text or not reference_text.strip():
        raise gr.Error("参照音声の内容を正確に文字起こししてください。")
    if len(reference_text.strip()) > 500:
        raise gr.Error("参照音声の文字起こしは500文字以内にしてください。")
    if not target_text or not target_text.strip():
        raise gr.Error("読み上げる文章を入力してください。")
    if len(target_text.strip()) > 500:
        raise gr.Error("読み上げる文章は500文字以内にしてください。")
    if not 0.8 <= float(speed) <= 1.2:
        raise gr.Error("速度は0.8～1.2の範囲にしてください。")

    validate_audio(reference_audio)
    chunks = split_japanese_text(target_text)
    if not chunks:
        raise gr.Error("読み上げる文章を確認してください。")

    fd, output_path = tempfile.mkstemp(prefix="voice_clone_", suffix=".wav")
    os.close(fd)

    try:
        progress(0.03, desc="参照音声の特徴を解析中")
        # Build the speaker/reference prompt once, then reuse it for every text chunk.
        voice_prompt = tts.create_voice_clone_prompt(
            ref_audio=reference_audio,
            ref_text=reference_text.strip(),
            x_vector_only_mode=False,
        )

        generated_audio = []
        sample_rate = None
        silence = None

        for index, chunk in enumerate(chunks, start=1):
            progress(
                0.05 + 0.88 * (index - 1) / len(chunks),
                desc=f"日本語音声を生成中（{index}/{len(chunks)}）",
            )
            wavs, current_rate = tts.generate_voice_clone(
                text=chunk,
                language="Japanese",
                voice_clone_prompt=voice_prompt,
                max_new_tokens=2048,
            )
            if not wavs:
                raise gr.Error("音声の一部を生成できませんでした。")
            audio = np.asarray(wavs[0], dtype=np.float32).reshape(-1)
            if audio.size == 0:
                raise gr.Error("生成された音声が空でした。")
            if sample_rate is None:
                sample_rate = int(current_rate)
                silence = np.zeros(int(sample_rate * 0.18), dtype=np.float32)
            elif sample_rate != int(current_rate):
                raise gr.Error("生成音声のサンプルレートが一致しません。")

            # Pitch-preserving time stretch; the voice identity stays in the model output.
            if abs(float(speed) - 1.0) > 0.001:
                audio = librosa.effects.time_stretch(y=audio, rate=float(speed))
            generated_audio.append(audio)
            if index < len(chunks):
                generated_audio.append(silence)

        combined = np.concatenate(generated_audio)
        sf.write(output_path, combined, sample_rate, subtype="PCM_16")
        if not Path(output_path).is_file() or Path(output_path).stat().st_size < 44:
            raise gr.Error("音声の生成に失敗しました。短い文章で再試行してください。")

        progress(1.0, desc="生成完了")
        return output_path
    except Exception:
        try:
            Path(output_path).unlink(missing_ok=True)
        except Exception:
            pass
        raise


with gr.Blocks(title="Voice Clone Studio — Japanese") as demo:
    gr.Markdown(
        "# 🎙️ Voice Clone Studio — Japanese\n"
        "保存した声サンプルを使って、日本語の読み上げ音声を生成します。\n\n"
        "**高品質モード：Qwen3-TTS 1.7B Base。参照音声は3～30秒、静かな場所で10秒前後を推奨します。**"
    )
    with gr.Row():
        with gr.Column():
            reference_audio = gr.Audio(label="声サンプル（WAV推奨）", type="filepath")
            reference_text = gr.Textbox(
                label="声サンプルの文字起こし",
                lines=3,
                placeholder="サンプルで実際に話した内容を正確に入力",
            )
            target_text = gr.Textbox(
                label="読み上げる文章",
                lines=5,
                max_lines=10,
                placeholder="ここに日本語の文章を入力",
            )
            speed = gr.Slider(0.8, 1.2, value=1.0, step=0.05, label="読み上げ速度")
            consent = gr.Checkbox(
                value=False,
                label="この声の本人、または権利者から明確な使用許可を得ています。",
            )
            generate_button = gr.Button("音声を生成", variant="primary")
        with gr.Column():
            output_audio = gr.Audio(label="生成された音声", type="filepath")

    generate_button.click(
        fn=synthesize,
        inputs=[reference_audio, reference_text, target_text, speed, consent],
        outputs=[output_audio],
        api_name="synthesize",
        concurrency_limit=1,
    )

demo.queue(default_concurrency_limit=1).launch(
    delete_cache=(3600, 3600),
    show_error=True,
)
