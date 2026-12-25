import socket, json, time, io, wave, os
import numpy as np, sounddevice as sd, librosa, tensorflow as tf
from faster_whisper import WhisperModel

SAMPLE_RATE = 16000
JAVA_PORT = 5050
LOCK_FILE = "/tmp/mac_speaking.lock"

if os.path.exists(LOCK_FILE):
    os.remove(LOCK_FILE)

# 1. Load KWS Model
interpreter = tf.lite.Interpreter(model_path="custom_kws.tflite")
interpreter.allocate_tensors()
inp_idx = interpreter.get_input_details()[0]['index']
out_idx = interpreter.get_output_details()[0]['index']

# 2. Load Whisper
print("[ASR] Initializing Faster-Whisper (Int8)...")
whisper = WhisperModel("base.en", device="cpu", compute_type="int8")

def send_to_java(payload):
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            s.connect(('127.0.0.1', JAVA_PORT))
            s.sendall((json.dumps(payload) + "\n").encode('utf-8'))
    except ConnectionRefusedError:
        pass

audio_buffer = np.zeros(SAMPLE_RATE, dtype=np.float32)

# Session tracking: False = Locked (Needs 'Hey Friday'), True = Unlocked (Listening to any sentence)
is_active_session = False
last_interaction_time = 0
SESSION_TIMEOUT = 20.0  # Seconds before it locks back up to Standby

print("\n=======================================================")
print("[EDGE] 2-PHASE SESSION ENGINE ACTIVE")
print("1. Standby: Ignored until you say 'Hey Friday'")
print("2. Active: Responds to every sentence you say")
print("=======================================================\n")

DETECTION_THRESHOLD = 0.70

with sd.InputStream(samplerate=SAMPLE_RATE, channels=1, dtype='float32') as stream:
    while True:
        # Hardware mic mute lock while macOS is speaking
        if os.path.exists(LOCK_FILE):
            stream.read(stream.read_available)
            audio_buffer.fill(0)
            time.sleep(0.1)
            continue

        # Check for session timeout
        if is_active_session and (time.time() - last_interaction_time > SESSION_TIMEOUT):
            is_active_session = False
            print("\n[SESSION EXPIRED] Returning to Standby. Say 'Hey Friday' to wake up.\n")
            send_to_java({"type": "partial", "text": "Awaiting 'Hey Friday' • Standby..."})

        chunk, _ = stream.read(3200) # 200ms
        audio_buffer = np.roll(audio_buffer, -3200)
        audio_buffer[-3200:] = chunk.flatten()

        rms = np.sqrt(np.mean(audio_buffer[-3200:]**2))

        # -------------------------------------------------------------
        # PHASE 1: STANDBY MODE (Only accepts "Hey Friday")
        # -------------------------------------------------------------
        if not is_active_session:
            if rms < 0.018:
                continue

            # Check TFLite model
            norm_audio = audio_buffer.copy()
            peak = np.max(np.abs(norm_audio))
            if peak > 0:
                norm_audio = norm_audio / peak

            mfcc = librosa.feature.mfcc(y=norm_audio, sr=SAMPLE_RATE, n_mfcc=40, hop_length=320).T[np.newaxis, ..., np.newaxis]
            interpreter.set_tensor(inp_idx, mfcc.astype(np.float32))
            interpreter.invoke()
            score = float(interpreter.get_tensor(out_idx)[0][0])

            if score > DETECTION_THRESHOLD:
                # Capture next 2.5s to verify "hey friday"
                cmd_audio, _ = stream.read(int(SAMPLE_RATE * 2.5))
                full_audio = np.concatenate((audio_buffer, cmd_audio.flatten()))

                wav_io = io.BytesIO()
                with wave.open(wav_io, 'wb') as wf:
                    wf.setnchannels(1)
                    wf.setsampwidth(2)
                    wf.setframerate(SAMPLE_RATE)
                    wf.writeframes((full_audio * 32767).astype(np.int16).tobytes())
                wav_io.seek(0)

                segments, _ = whisper.transcribe(wav_io, beam_size=5, vad_filter=True)
                transcript = " ".join([s.text for s in segments]).strip()
                clean_text = transcript.lower()

                # Strictly verify wake word
                if "friday" in clean_text:
                    print(f"\n>>> [WAKE WORD DETECTED]: \"{transcript}\"")
                    print(">>> [SESSION UNLOCKED]: I am now listening to ALL your sentences!")
                    is_active_session = True
                    last_interaction_time = time.time()
                    
                    send_to_java({"type": "final", "text": transcript, "latency": 150})
                    audio_buffer.fill(0)
                    time.sleep(1.0)
                else:
                    print(f"--- [IGNORED IN STANDBY]: Heard '{transcript}' (Not 'Hey Friday')")
                    audio_buffer.fill(0)

        # -------------------------------------------------------------
        # PHASE 2: ACTIVE SESSION MODE (Processes EVERY sentence you say)
        # -------------------------------------------------------------
        else:
            # Voice Activity Gate: Detect when you start speaking any sentence
            if rms > 0.035:
                t_start = time.time()
                print("\n>>> [ACTIVE SESSION] User speaking... Capturing sentence...")
                send_to_java({"type": "partial", "text": "LISTENING..."})

                # Ingest 3.5 seconds of your speech
                cmd_audio, _ = stream.read(int(SAMPLE_RATE * 3.5))

                cmd_flat = cmd_audio.flatten()
                peak = np.max(np.abs(cmd_flat))
                if peak > 0:
                    cmd_flat = cmd_flat / peak * 0.95

                wav_io = io.BytesIO()
                with wave.open(wav_io, 'wb') as wf:
                    wf.setnchannels(1)
                    wf.setsampwidth(2)
                    wf.setframerate(SAMPLE_RATE)
                    wf.writeframes((cmd_flat * 32767).astype(np.int16).tobytes())
                wav_io.seek(0)

                segments, _ = whisper.transcribe(wav_io, beam_size=5, vad_filter=True)
                transcript = " ".join([s.text for s in segments]).strip()
                total_latency = int((time.time() - t_start) * 1000)

                if len(transcript) > 2:
                    print(f">>> [COMMAND EXECUTED]: \"{transcript}\" ({total_latency} ms)")
                    last_interaction_time = time.time()  # Reset the 10-second timer
                    send_to_java({"type": "final", "text": transcript, "latency": total_latency})
                else:
                    print(">>> [EMPTY SPEECH]: Heard silence/clicks.")

                audio_buffer.fill(0)
                time.sleep(1.0)