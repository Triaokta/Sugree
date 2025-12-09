package com.dicoding.sugree.helper

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.exp

class TFLiteHelper(context: Context) {

    private lateinit var interpreter: Interpreter
    private var classNames: List<String> = emptyList()
    private var isInputQuantized = false
    private var isOutputQuantized = false
    private var hasBuiltInPreprocessing = false

    companion object {
        private const val TAG = "TFLiteHelper"
        private const val MODEL_FILENAME = "model_compatible.tflite"
        private const val CLASS_NAMES_FILENAME = "class_names.txt"
        private const val INPUT_SIZE = 224
    }

    init {
        try {
            val model = loadModelFile(context, MODEL_FILENAME)
            interpreter = Interpreter(model)
            loadClassNames(context)
            
            val inputTensor = interpreter.getInputTensor(0)
            val outputTensor = interpreter.getOutputTensor(0)
            
            val inputDataType = inputTensor.dataType()
            val outputDataType = outputTensor.dataType()
            
            isInputQuantized = inputDataType.toString() == "UINT8"
            isOutputQuantized = outputDataType.toString() == "UINT8"
            
            // Cek apakah model punya preprocessing built-in
            // Model dengan preprocessing built-in biasanya UINT8 dengan scale tertentu
            if (isInputQuantized) {
                val quantParams = inputTensor.quantizationParams()
                val scale = quantParams.scale
                val zeroPoint = quantParams.zeroPoint
                
                // Jika scale mendekati 1/255 atau 1/127.5, kemungkinan ada preprocessing
                hasBuiltInPreprocessing = (scale > 0.003f && scale < 0.01f)
                
                Log.d(TAG, "🔧 Quantization - Scale: $scale, ZeroPoint: $zeroPoint")
                Log.d(TAG, "🔧 Built-in preprocessing: $hasBuiltInPreprocessing")
            }
            
            Log.d(TAG, "✅ Model loaded successfully")
            Log.d(TAG, "📄 Classes: ${classNames.size}")
            Log.d(TAG, "🔧 Input: $inputDataType | Output: $outputDataType")

        } catch (e: Exception) {
            Log.e(TAG, "❌ Error initializing TFLiteHelper", e)
        }
    }

    private fun loadModelFile(context: Context, modelPath: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelPath)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, fileDescriptor.startOffset, fileDescriptor.declaredLength)
    }

    private fun loadClassNames(context: Context) {
        val inputStream = context.assets.open(CLASS_NAMES_FILENAME)
        val reader = BufferedReader(InputStreamReader(inputStream))
        classNames = reader.readLines()
        reader.close()
    }

    /**
     * UINT8 preprocessing - untuk model dengan built-in preprocessing
     * Langsung input RGB [0-255]
     */
    private fun preprocessBitmapUINT8Simple(bitmap: Bitmap): ByteBuffer {
        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val byteBuffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3)
        byteBuffer.order(ByteOrder.nativeOrder())

        val intValues = IntArray(INPUT_SIZE * INPUT_SIZE)
        resized.getPixels(intValues, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        for (pixelValue in intValues) {
            byteBuffer.put(((pixelValue shr 16) and 0xFF).toByte()) // R
            byteBuffer.put(((pixelValue shr 8) and 0xFF).toByte())  // G
            byteBuffer.put((pixelValue and 0xFF).toByte())           // B
        }

        byteBuffer.rewind()
        return byteBuffer
    }

    /**
     * FLOAT32 preprocessing - EfficientNetV2 style
     * Normalisasi [-1, 1]
     */
    private fun preprocessBitmapFLOAT32(bitmap: Bitmap): ByteBuffer {
        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val byteBuffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3) // 4 bytes per float
        byteBuffer.order(ByteOrder.nativeOrder())

        val intValues = IntArray(INPUT_SIZE * INPUT_SIZE)
        resized.getPixels(intValues, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        for (pixelValue in intValues) {
            // EfficientNetV2 preprocessing: normalize to [-1, 1]
            val r = ((pixelValue shr 16 and 0xFF) / 127.5f) - 1.0f
            val g = ((pixelValue shr 8 and 0xFF) / 127.5f) - 1.0f
            val b = ((pixelValue and 0xFF) / 127.5f) - 1.0f
            
            byteBuffer.putFloat(r)
            byteBuffer.putFloat(g)
            byteBuffer.putFloat(b)
        }

        byteBuffer.rewind()
        return byteBuffer
    }

    /** Softmax untuk normalisasi output */
    private fun applySoftmax(logits: FloatArray): FloatArray {
        val maxLogit = logits.maxOrNull() ?: 0f
        val exps = logits.map { exp((it - maxLogit).toDouble()).toFloat() }
        val sumExp = exps.sum()
        return exps.map { it / sumExp }.toFloatArray()
    }

    /** Dequantize output UINT8 */
    private fun dequantizeOutput(output: ByteArray): FloatArray {
        val outputTensor = interpreter.getOutputTensor(0)
        val quantParams = outputTensor.quantizationParams()
        val scale = quantParams.scale
        val zeroPoint = quantParams.zeroPoint
        
        return output.map { byte ->
            val unsigned = byte.toInt() and 0xFF
            (unsigned - zeroPoint) * scale
        }.toFloatArray()
    }

    /** Klasifikasi dengan auto-detection */
    fun classifyImageWithConfidence(bitmap: Bitmap): Pair<String, Float> {
        val startTime = System.currentTimeMillis()
        
        val probabilities: FloatArray = when {
            // Case 1: UINT8 input dengan built-in preprocessing
            isInputQuantized -> {
                Log.d(TAG, "🔧 Using UINT8 input preprocessing")
                val inputBuffer = preprocessBitmapUINT8Simple(bitmap)
                
                if (isOutputQuantized) {
                    val output = ByteArray(classNames.size)
                    interpreter.run(inputBuffer, output)
                    dequantizeOutput(output)
                } else {
                    val output = Array(1) { FloatArray(classNames.size) }
                    interpreter.run(inputBuffer, output)
                    output[0]
                }
            }
            
            // Case 2: FLOAT32 input - perlu preprocessing manual
            else -> {
                Log.d(TAG, "🔧 Using FLOAT32 input preprocessing (EfficientNetV2 style)")
                val inputBuffer = preprocessBitmapFLOAT32(bitmap)
                val output = Array(1) { FloatArray(classNames.size) }
                interpreter.run(inputBuffer, output)
                output[0]
            }
        }

        val inferenceTime = System.currentTimeMillis() - startTime
        
        // Log raw output
        Log.d(TAG, "📊 Raw probabilities (before softmax):")
        val rawTop3 = probabilities.indices.sortedByDescending { probabilities[it] }.take(3)
        rawTop3.forEachIndexed { rank, idx ->
            Log.d(TAG, "  ${rank + 1}. ${classNames[idx]}: ${probabilities[idx]}")
        }

        // Cek apakah output sudah berupa probabilities atau masih logits
        val sumProb = probabilities.sum()
        val needsSoftmax = sumProb < 0.9f || sumProb > 1.1f
        
        val finalProbs = if (needsSoftmax) {
            Log.d(TAG, "🔄 Applying softmax (sum was $sumProb)")
            applySoftmax(probabilities)
        } else {
            Log.d(TAG, "✅ Output already normalized (sum=$sumProb)")
            probabilities
        }

        // Top 5 results
        val sortedIndices = finalProbs.indices.sortedByDescending { finalProbs[it] }
        
        Log.d(TAG, "📊 Top 5 predictions:")
        sortedIndices.take(5).forEachIndexed { rank, classIdx ->
            val confidence = finalProbs[classIdx]
            val className = classNames[classIdx]
            Log.d(TAG, "  ${rank + 1}. $className: ${(confidence * 100).format(2)}%")
        }

        val topIndex = sortedIndices.first()
        val topLabel = classNames[topIndex]
        val topConfidence = finalProbs[topIndex]

        Log.d(TAG, "🎯 Result: $topLabel (${(topConfidence * 100).format(1)}%) in ${inferenceTime}ms")
        
        return Pair(topLabel, topConfidence)
    }

    private fun Float.format(digits: Int) = "%.${digits}f".format(this)

    fun getInterpreterInfo(): String {
        return "Model: ${classNames.size} classes | Input: ${if (isInputQuantized) "UINT8" else "FLOAT32"} | Output: ${if (isOutputQuantized) "UINT8" else "FLOAT32"}"
    }

    fun getClassNames(): List<String> = classNames

    fun isInitialized(): Boolean = ::interpreter.isInitialized

    fun close() {
        if (::interpreter.isInitialized) interpreter.close()
    }
}
