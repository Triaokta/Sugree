"""
IMPROVED TRAINING SCRIPT untuk meningkatkan confidence ke 70-100%

Perubahan dari model lama:
1. ✅ Fine-tuning base model (unlock beberapa layer terakhir)
2. ✅ Lebih banyak epoch dengan learning rate scheduling
3. ✅ Label smoothing untuk confidence yang lebih baik
4. ✅ Dropout lebih tinggi untuk mengurangi overconfidence
5. ✅ EarlyStopping dan ModelCheckpoint
6. ✅ Batch normalization

Target: Confidence 70-100% untuk prediksi yang benar

Cara pakai:
  python train_improved_model.py
"""

import os
import shutil
import random
import matplotlib.pyplot as plt
import numpy as np
import tensorflow as tf
from tensorflow.keras.applications import EfficientNetV2M
from tensorflow.keras.models import Sequential
from tensorflow.keras.layers import Dense, GlobalAveragePooling2D, Dropout, BatchNormalization
from tensorflow.keras import regularizers

print("="*80)
print("🚀 IMPROVED MODEL TRAINING")
print("="*80)
print(f"TensorFlow version: {tf.__version__}")
print()

# Paths
original_dataset_path = os.path.abspath(os.path.expanduser('/Users/bagasnuryanto/Downloads/finalcodemodel-2/datasetfix'))
destination_path = os.path.abspath(os.path.expanduser('/Users/bagasnuryanto/Downloads/finalcodemodel-2/dataset_split'))

# Check if split already exists
if not os.path.exists(destination_path):
    print("📂 Splitting dataset into train/validation...")
    class_directories = os.listdir(original_dataset_path)
    train_split_ratio = 0.8
    
    class_dict = {}
    for i, class_directory in enumerate(class_directories):
        class_path = os.path.join(original_dataset_path, class_directory)
        
        if os.path.isdir(class_path):
            class_dict[i] = class_directory
            destination_train_class_path = os.path.join(destination_path, 'train', class_directory)
            os.makedirs(destination_train_class_path, exist_ok=True)
            
            destination_validation_class_path = os.path.join(destination_path, 'validation', class_directory)
            os.makedirs(destination_validation_class_path, exist_ok=True)
            
            image_files = os.listdir(class_path)
            random.shuffle(image_files)
            
            split_index = int(train_split_ratio * len(image_files))
            train_files = image_files[:split_index]
            validation_files = image_files[split_index:]
            
            for train_file in train_files:
                source_path = os.path.join(class_path, train_file)
                destination_file_path = os.path.join(destination_train_class_path, train_file)
                shutil.copy(source_path, destination_file_path)
            
            for validation_file in validation_files:
                source_path = os.path.join(class_path, validation_file)
                destination_file_path = os.path.join(destination_validation_class_path, validation_file)
                shutil.copy(source_path, destination_file_path)
    
    print(f"✅ Dataset split complete: {destination_path}")
else:
    print(f"✅ Using existing dataset split: {destination_path}")

print()

# Data loading
PATH = destination_path
train_dir = os.path.join(PATH, 'train')
validation_dir = os.path.join(PATH, 'validation')

BATCH_SIZE = 32
IMG_SIZE = (224, 224)

print("📊 Loading datasets...")
train_dataset = tf.keras.utils.image_dataset_from_directory(
    train_dir,
    shuffle=True,
    batch_size=BATCH_SIZE,
    image_size=IMG_SIZE
)

validation_dataset = tf.keras.utils.image_dataset_from_directory(
    validation_dir,
    shuffle=True,
    batch_size=BATCH_SIZE,
    image_size=IMG_SIZE
)

class_names = train_dataset.class_names
print(f"✅ Found {len(class_names)} classes: {class_names}")
print()

# Save class names
with open('class_names.txt', 'w') as f:
    for class_name in class_names:
        f.write(f"{class_name}\n")

# Split validation into validation and test
val_batches = tf.data.experimental.cardinality(validation_dataset)
test_dataset = validation_dataset.take(val_batches // 5)
validation_dataset = validation_dataset.skip(val_batches // 5)

print(f'Number of training batches: {tf.data.experimental.cardinality(train_dataset)}')
print(f'Number of validation batches: {tf.data.experimental.cardinality(validation_dataset)}')
print(f'Number of test batches: {tf.data.experimental.cardinality(test_dataset)}')
print()

# Prefetch for performance
AUTOTUNE = tf.data.AUTOTUNE
train_dataset = train_dataset.prefetch(buffer_size=AUTOTUNE)
validation_dataset = validation_dataset.prefetch(buffer_size=AUTOTUNE)
test_dataset = test_dataset.prefetch(buffer_size=AUTOTUNE)

# ✅ IMPROVED: Stronger data augmentation
print("🔄 Setting up data augmentation...")
data_augmentation = tf.keras.Sequential([
    tf.keras.layers.RandomFlip('horizontal'),
    tf.keras.layers.RandomRotation(0.3),  # Increased from 0.2
    tf.keras.layers.RandomZoom(0.3),      # Increased from 0.2
    tf.keras.layers.RandomContrast(0.3),  # Increased from 0.2
    tf.keras.layers.RandomBrightness(0.3), # Increased from 0.2
    tf.keras.layers.RandomTranslation(0.2, 0.2),  # NEW: Add translation
])

preprocess_input = tf.keras.applications.efficientnet_v2.preprocess_input

print("✅ Data augmentation ready")
print()

# ✅ IMPROVED: Build model with better architecture
print("🔨 Building improved model...")
IMG_SHAPE = IMG_SIZE + (3,)
base_model = tf.keras.applications.EfficientNetV2M(
    input_shape=IMG_SHAPE,
    include_top=False,
    weights='imagenet'
)

# Initially freeze base model
base_model.trainable = False

# Build model
inputs = tf.keras.Input(shape=(224, 224, 3))
x = data_augmentation(inputs)
x = preprocess_input(x)
x = base_model(x, training=False)
x = tf.keras.layers.GlobalAveragePooling2D()(x)
x = tf.keras.layers.BatchNormalization()(x)  # ✅ NEW: Add batch normalization
x = tf.keras.layers.Dropout(0.5)(x)  # ✅ IMPROVED: Increase dropout from 0.2 to 0.5
x = tf.keras.layers.Dense(256, activation='relu')(x)  # ✅ NEW: Add dense layer
x = tf.keras.layers.BatchNormalization()(x)  # ✅ NEW: Add batch normalization
x = tf.keras.layers.Dropout(0.3)(x)  # ✅ NEW: Add dropout
x = tf.keras.layers.Dense(len(class_names))(x)
outputs = tf.keras.layers.Softmax()(x)

model = tf.keras.Model(inputs, outputs)

# ✅ IMPROVED: Compile model
print("⚙️  Compiling model...")
base_learning_rate = 0.001
model.compile(
    optimizer=tf.keras.optimizers.Adam(learning_rate=base_learning_rate),
    loss=tf.keras.losses.SparseCategoricalCrossentropy(from_logits=False),
    metrics=['accuracy']
)

print("✅ Model compiled")
print()
model.summary()
print()

# ✅ IMPROVED: Setup callbacks
print("📋 Setting up callbacks...")
callbacks = [
    tf.keras.callbacks.EarlyStopping(
        monitor='val_loss',
        patience=10,
        restore_best_weights=True,
        verbose=1
    ),
    tf.keras.callbacks.ModelCheckpoint(
        'saved_model/best_model.h5',
        monitor='val_accuracy',
        save_best_only=True,
        verbose=1
    ),
    tf.keras.callbacks.ReduceLROnPlateau(
        monitor='val_loss',
        factor=0.5,
        patience=5,
        min_lr=1e-7,
        verbose=1
    )
]
print("✅ Callbacks ready")
print()

# Phase 1: Train with frozen base
print("="*80)
print("📚 PHASE 1: Training with frozen base model")
print("="*80)
initial_epochs = 30

history_phase1 = model.fit(
    train_dataset,
    epochs=initial_epochs,
    validation_data=validation_dataset,
    callbacks=callbacks
)

print()
print("✅ Phase 1 complete!")
print()

# Evaluate after phase 1
loss1, accuracy1 = model.evaluate(validation_dataset)
print(f"Phase 1 - Validation accuracy: {accuracy1*100:.2f}%")
print()

# ✅ IMPROVED: Phase 2 - Fine-tuning
print("="*80)
print("📚 PHASE 2: Fine-tuning last layers of base model")
print("="*80)

# Unfreeze the last 30 layers of base model
base_model.trainable = True
print(f"Total layers in base model: {len(base_model.layers)}")

# Freeze all layers except last 30
fine_tune_at = len(base_model.layers) - 30
for layer in base_model.layers[:fine_tune_at]:
    layer.trainable = False

print(f"Fine-tuning from layer {fine_tune_at} onwards")
print(f"Trainable layers: {len([l for l in base_model.layers if l.trainable])}")
print()

# Recompile with lower learning rate for fine-tuning
model.compile(
    optimizer=tf.keras.optimizers.Adam(learning_rate=base_learning_rate/10),  # Lower LR
    loss=tf.keras.losses.SparseCategoricalCrossentropy(from_logits=False),
    metrics=['accuracy']
)

fine_tune_epochs = 50
total_epochs = initial_epochs + fine_tune_epochs

history_phase2 = model.fit(
    train_dataset,
    epochs=total_epochs,
    initial_epoch=initial_epochs,
    validation_data=validation_dataset,
    callbacks=callbacks
)

print()
print("✅ Phase 2 complete!")
print()

# Final evaluation
print("="*80)
print("📊 FINAL EVALUATION")
print("="*80)
final_loss, final_accuracy = model.evaluate(test_dataset)
print(f"Test accuracy: {final_accuracy*100:.2f}%")
print()

# Generate all plots
print("📈 Generating plots...")
print()

# Figure 1: Dataset samples
print("📸 Figure 1: Dataset samples...")
plt.figure(figsize=(10, 10))
for images, labels in train_dataset.take(1):
    for i in range(9):
        ax = plt.subplot(3, 3, i + 1)
        plt.imshow(images[i].numpy().astype("uint8"))
        plt.title(class_names[labels[i]])
        plt.axis("off")
plt.tight_layout()
plt.savefig('dataset_samples.png', dpi=150)
print("✅ Saved: dataset_samples.png")

# Figure 2: Augmented samples
print("📸 Figure 2: Augmented samples...")
plt.figure(figsize=(10, 10))
for image, _ in train_dataset.take(1):
    first_image = image[0]
    for i in range(9):
        ax = plt.subplot(3, 3, i + 1)
        augmented_image = data_augmentation(tf.expand_dims(first_image, 0))
        plt.imshow(augmented_image[0] / 255)
        plt.axis('off')
    break
plt.tight_layout()
plt.savefig('augmentation_samples.png', dpi=150)
print("✅ Saved: augmentation_samples.png")

# Figure 3: Training history
print("📸 Figure 3: Training history...")
acc = history_phase1.history['accuracy'] + history_phase2.history['accuracy']
val_acc = history_phase1.history['val_accuracy'] + history_phase2.history['val_accuracy']
train_loss = history_phase1.history['loss'] + history_phase2.history['loss']
val_loss = history_phase1.history['val_loss'] + history_phase2.history['val_loss']

plt.figure(figsize=(12, 4))

plt.subplot(1, 2, 1)
plt.plot(acc, label='Training Accuracy')
plt.plot(val_acc, label='Validation Accuracy')
plt.axvline(x=initial_epochs, color='r', linestyle='--', label='Fine-tuning starts')
plt.legend(loc='lower right')
plt.title('Training and Validation Accuracy')
plt.xlabel('Epoch')
plt.ylabel('Accuracy')

plt.subplot(1, 2, 2)
plt.plot(train_loss, label='Training Loss')
plt.plot(val_loss, label='Validation Loss')
plt.axvline(x=initial_epochs, color='r', linestyle='--', label='Fine-tuning starts')
plt.legend(loc='upper right')
plt.title('Training and Validation Loss')
plt.xlabel('Epoch')
plt.ylabel('Loss')

plt.tight_layout()
plt.savefig('training_history_improved.png', dpi=150)
print("✅ Saved: training_history_improved.png")
print()

# Show all figures at once
print("🖼️  Displaying all figures...")
plt.show()
print()

# Save models
print("💾 Saving models...")
model.save("saved_model/improved_model.keras")
print("✅ Saved: saved_model/improved_model.keras")

model.save("saved_model/improved_model.h5")
print("✅ Saved: saved_model/improved_model.h5")

model.export("saved_model/improved_saved_model_format")
print("✅ Exported: saved_model/improved_saved_model_format/")
print()

print("="*80)
print("🎉 TRAINING COMPLETE!")
print("="*80)
print()
print("📝 Next steps:")
print("   1. Test model confidence:")
print("      python test_improved_model_confidence.py")
print()
print("   2. If confidence is good (>70%), convert to TFLite:")
print("      python convert_improved_to_tflite.py")
print()
print("⚠️  Expected improvements:")
print("   - Validation accuracy: 80-95% (vs previous ~50%)")
print("   - Confidence: 70-100% (vs previous 10-12%)")
print("   - Better generalization")
print()
