# train_kws.py
import glob
import random
import numpy as np
import librosa
import tensorflow as tf

SAMPLE_RATE = 16000
N_MFCC = 40

def load_audio(path):
    y, _ = librosa.load(path, sr=SAMPLE_RATE)
    if len(y) < SAMPLE_RATE:
        return np.pad(y, (0, SAMPLE_RATE - len(y)))
    return y[:SAMPLE_RATE]

keyword_files = glob.glob("dataset/keyword/*.wav")
unknown_files = glob.glob("dataset/unknown/*.wav")
noise_files   = glob.glob("dataset/noise/*.wav")

print(f"Loaded: {len(keyword_files)} keywords, {len(unknown_files)} unknowns, {len(noise_files)} noise files.")
noise_bank = [load_audio(f) for f in noise_files]

X_audio, y_labels = [], []

# 1. Augment Keyword Samples (Class 1)
for f in keyword_files:
    raw = load_audio(f)
    X_audio.append(raw); y_labels.append(1)
    for _ in range(16):
        shifted = np.roll(raw, random.randint(-1600, 1600))
        if noise_bank and random.random() > 0.2:
            shifted += random.uniform(0.04, 0.2) * random.choice(noise_bank)
        X_audio.append(shifted); y_labels.append(1)

# 2. Augment Unknown Words (Class 0)
for f in unknown_files:
    raw = load_audio(f)
    X_audio.append(raw); y_labels.append(0)
    for _ in range(8):
        shifted = np.roll(raw, random.randint(-1200, 1200))
        X_audio.append(shifted); y_labels.append(0)

# 3. Augment Background Noise & Silence (Class 0)
for n in noise_bank:
    for _ in range(10):
        X_audio.append(n * random.uniform(0.1, 0.8)); y_labels.append(0)

print(f"Total augmented dataset: {len(X_audio)} samples.")

# Extract MFCC Spectrogram Features
X_features = [librosa.feature.mfcc(y=a, sr=SAMPLE_RATE, n_mfcc=N_MFCC, hop_length=320).T for a in X_audio]
X_data = np.array(X_features)[..., np.newaxis]
y_data = np.array(y_labels)

# Microcontroller DS-CNN Architecture (<40 KB Footprint)
model = tf.keras.models.Sequential([
    tf.keras.layers.Input(shape=X_data[0].shape),
    tf.keras.layers.Conv2D(16, (3, 3), activation='relu', padding='same'),
    tf.keras.layers.MaxPooling2D((2, 2)),
    tf.keras.layers.DepthwiseConv2D((3, 3), activation='relu', padding='same'),
    tf.keras.layers.Conv2D(32, (1, 1), activation='relu'),
    tf.keras.layers.GlobalAveragePooling2D(),
    tf.keras.layers.Dropout(0.2),
    tf.keras.layers.Dense(1, activation='sigmoid')
])

model.compile(optimizer='adam', loss='binary_crossentropy', metrics=['accuracy'])
model.fit(X_data, y_data, epochs=25, batch_size=32, validation_split=0.15, shuffle=True)

# INT8 Quantization
converter = tf.lite.TFLiteConverter.from_keras_model(model)
converter.optimizations = [tf.lite.Optimize.DEFAULT]
converter.representative_dataset = lambda: ([X_data[i:i+1].astype(np.float32)] for i in range(40))
tflite_quant_model = converter.convert()

with open("custom_kws.tflite", "wb") as f:
    f.write(tflite_quant_model)

print(f"\n[SUCCESS] Model saved as custom_kws.tflite ({len(tflite_quant_model)/1024:.2f} KB)")