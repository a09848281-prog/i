import os
import re
import tempfile
from pathlib import Path

import numpy as np

import gradio as gr
import soundfile as sf
import spaces
from f5_tts.api import F5TTS
from huggingface_hub import hf_hub_download

MODEL_REPO = "Jmica/F5TTS"
MODEL_REVISION = "6bed3f318d92e37b97164ece0e2f90153b09a4e5"
MODEL_FILE = "JA_21999120/model_21999120.pt"
VOCAB_FILE = "JA_21999120/vocab_japanese.txt"

# Load at module startup as recommended for ZeroGPU CUDA emulation.
checkpoint = hf_hub_download(
    repo_id=MODEL_REPO,
    filename=MODEL_FILE,
    revision=MODEL_REVISION,
)
vocab = hf_hub_download(
    repo_id=MODEL_REPO,
    filename=VOCAB_FILE,
    revision=MODEL_REVISION,
)
tts = F5TTS(
    model="F5TTS_Base",
    ckpt_file=checkpoint,
    vocab_file=vocab,
    device="cuda",
)


def validate_audio(path: str) -> None:
    if not path or not Path(path).is_file():
        raise gr.Error("参照音声ファイルを選択してください。")
    try:
        details = sf.info(path)
    except Exception as exc:
        raise gr.Error("WAV音声を読み取れません。") from exc
    if details.duration < 3:
        raise gr.Error("参照音声は3秒以上にしてください。")
    if details.duration > 30:
        raise gr.Error("参照音声は30秒以内にしてください。")
    if details.channels > 2:
        raise gr.Error("音声チャンネル数が多すぎます。")
    if details.samplerate < 8000 or details.samplerate > 96000:
        raise gr.Error("対応していないサンプルレートです。")


def split_japanese_text(text: str, max_chars: int = 90) -> list[str]:
    """Split Japanese text into short, sentence-aware chunks."""
    remaining = re.sub(r"\\s+", " ", text).strip()
    chunks: list[str] = []
    while len(remaining) > max_chars:
        cut = max_chars
        # Prefer punctuation near the end of the target window.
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
        generated_audio = []
        sample_rate = None
        silence = None

        for index, chunk in enumerate(chunks, start=1):
            progress(
                (index - 1) / len(chunks),
                desc=f"日本語音声を生成中（{index}/{len(chunks)}）",
            )
            audio, current_rate, _ = tts.infer(
                ref_file=reference_audio,
                ref_text=reference_text.strip(),
                gen_text=chunk,
                speed=float(speed),
                nfe_step=32,
                cfg_strength=2.0,
                file_wave=None,
            )
            audio = np.asarray(audio, dtype=np.float32).reshape(-1)
            if audio.size == 0:
                raise gr.Error("音声の一部を生成できませんでした。")
            if sample_rate is None:
                sample_rate = int(current_rate)
                silence = np.zeros(int(sample_rate * 0.18), dtype=np.float32)
            elif sample_rate != int(current_rate):
                raise gr.Error("生成音声のサンプルレートが一致しません。")
            generated_audio.append(audio)
            if index < len(chunks):
                generated_audio.append(silence)

        combined_audio = np.concatenate(generated_audio)
        sf.write(output_path, combined_audio, sample_rate)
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
        "本人の許可を得た声サンプルを使って、日本語の読み上げ音声を生成します。\n\n"
        "**参照音声は3～30秒。静かな場所で録音し、文字起こしは録音内容と正確に合わせてください。**"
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
