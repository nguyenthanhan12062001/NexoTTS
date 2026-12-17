package com.nexo.tts.core.nativetts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import com.nexo.tts.core.model.VietnameseTextNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonO
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.zip.ZipFile
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.PI
import kotlin.math.round

class VieNeuNanoEngine(
    private val modelDir: File,
    private val numThreads: Int = 4,
) {
    private val tag = "VieNeuNanoEngine"
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val sessionOptions = OrtSession.SessionOptions().apply {
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        setIntraOpNumThreads(numThreads)
        setInterOpNumThreads(1)
        addConfigEntry("session.intra_op.allow_spinning", "0")
    }

    private val textSession: OrtSession
    private val durSession: OrtSession
    private val veSession: OrtSession
    private val decSession: OrtSession

    private val config: Map<String, Any?>
    private val vocab: Map<String, Long>
    private val bos: Long
    private val eos: Long
    private val pad: Long
    private val group: Int
    private val refMaxFrames: Int
    private val fps: Float
    private val nullSpk: FloatArray // [192]
    private val nullStyle: FloatArray // [50 * 256]
    private val latMean: FloatArray?
    private val latStd: FloatArray?
    private val latScale: Float
    private val nullCtx: Array<Array<FloatArray>> // [1, L, 256]
    private val nullMask: Array<BooleanArray> // [1, L]

    init {
        val configFile = File(modelDir, "config.json")
        val configText = configFile.readText(Charsets.UTF_8)
        val jsonObj = Json.parseToJsonElement(configText) as JsonObject
        
        vocab = jsonObj["vocab"]?.let { el ->
            (el as? JsonObject)?.mapValues { entry -> entry.value.jsonPrimitive.content.toLong() }
        } ?: emptyMap()

        bos = jsonObj["bos_id"]?.jsonPrimitive?.content?.toLong() ?: 1L
        eos = jsonObj["eos_id"]?.jsonPrimitive?.content?.toLong() ?: 2L
        pad = jsonObj["pad_id"]?.jsonPrimitive?.content?.toLong() ?: 0L
        group = jsonObj["group"]?.jsonPrimitive?.content?.toInt() ?: 6
        refMaxFrames = jsonObj["ref_max_frames"]?.jsonPrimitive?.content?.toInt() ?: 140
        fps = jsonObj["flow_fps"]?.jsonPrimitive?.content?.toFloat() ?: 15.625f
        latScale = jsonObj["latent_scale"]?.jsonPrimitive?.content?.toFloat() ?: 0.25f

        val constantsFile = File(modelDir, "constants.npz")
        val npzData = readConstantsNpz(constantsFile)
        nullSpk = npzData["null_spk"] ?: FloatArray(192)
        nullStyle = npzData["null_style"] ?: FloatArray(50 * 256)
        latMean = npzData["latent_mean"]
        latStd = npzData["latent_std"]

        textSession = env.createSession(File(modelDir, "text_encoder.onnx").absolutePath, sessionOptions)
        durSession = env.createSession(File(modelDir, "duration_predictor.onnx").absolutePath, sessionOptions)
        veSession = env.createSession(File(modelDir, "vector_estimator.onnx").absolutePath, sessionOptions)
        decSession = env.createSession(File(modelDir, "codec_decoder.onnx").absolutePath, sessionOptions)

        // Precompute null context
        val nullIds = longArrayOf(bos, eos)
        val idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(nullIds), longArrayOf(1, 2))
        val styleTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(nullStyle),
            longArrayOf(1, 50, 256)
        )
        val textOutputs = textSession.run(mapOf("ids" to idsTensor, "style" to styleTensor))
        nullCtx = textOutputs[0].value as Array<Array<FloatArray>>
        nullMask = arrayOf(booleanArrayOf(true, true))

        idsTensor.close()
        styleTensor.close()
        textOutputs.close()
        config = emptyMap()
    }

    private fun readConstantsNpz(file: File): Map<String, FloatArray> {
        val result = mutableMapOf<String, FloatArray>()
        ZipFile(file).use { zip ->
            for (entry in zip.entries()) {
                if (entry.name.endsWith(".npy")) {
                    val key = entry.name.removeSuffix(".npy")
                    zip.getInputStream(entry).use { input ->
                        val bytes = input.readBytes()
                        // Parse numpy npy header simplified for float32 array
                        val dataOffset = findNpyDataOffset(bytes)
                        val floatBuf = java.nio.ByteBuffer.wrap(bytes, dataOffset, bytes.size - dataOffset)
                            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            .asFloatBuffer()
                        val arr = FloatArray(floatBuf.remaining())
                        floatBuf.get(arr)
                        result[key] = arr
                    }
                }
            }
        }
        return result
    }

    private fun findNpyDataOffset(bytes: ByteArray): Int {
        // Simple heuristic: look for major/minor version byte followed by header len
        for (i in 0 until minOf(bytes.size - 10, 256)) {
            if (bytes[i] == 0x93.toByte() && bytes[i+1] == 'N'.code.toByte() && bytes[i+2] == 'U'.code.toByte()) {
                val headerLen = if (bytes[6] == 1.toByte()) {
                    ((bytes[8].toInt() and 0xFF) shl 8) or (bytes[7].toInt() and 0xFF)
                } else {
                    ((bytes[11].toInt() and 0xFF) shl 24) or
                        ((bytes[10].toInt() and 0xFF) shl 16) or
                        ((bytes[9].toInt() and 0xFF) shl 8) or
                        (bytes[8].toInt() and 0xFF)
                }
                return 10 + headerLen + (if (bytes[6] == 1.toByte()) 0 else 6)
            }
        }
        return 128 // fallback
    }

    fun encodePhones(phones: String): LongArray {
        val ids = mutableListOf(bos)
        for (ch in phones) {
            val idx = vocab[ch.toString()]
            if (idx != null) {
                ids.add(idx)
            }
        }
        ids.add(eos)
        return ids.toLongArray()
    }

    fun infer(
        phones: String,
        speakerEmb: FloatArray,
        styleTokens: FloatArray,
        steps: Int = 16,
        cfg: Float = 3.0f,
        speed: Float = 1.0f,
        seed: Long = 1234L,
    ): FloatArray {
        val ids = encodePhones(phones)
        val L = ids.size
        val idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, L.toLong()))
        val styleTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(styleTokens), longArrayOf(1, 50, 256))
        
        val textOutputs = textSession.run(mapOf("ids" to idsTensor, "style" to styleTensor))
        val ctx = textOutputs[0].value as Array<Array<FloatArray>> // [1, L, 256]
        textOutputs.close()

        val mask = Array(1) { BooleanArray(L) { true } }
        val spkTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(speakerEmb), longArrayOf(1, 192))
        val maskTensor = OnnxTensor.createTensor(env, mask)

        val durOutputs = durSession.run(mapOf("ctx" to textOutputs[0], "ctx_mask" to maskTensor, "spk" to spkTensor))
        val logSecs = (durOutputs[0].value as Array<FloatArray>)[0][0]
        durOutputs.close()

        val secs = minOf(exp(logSecs) / maxOf(speed, 1e-3f), 15.0f)
        val T = maxOf(2, round(secs * fps).toInt())

        // Initial normal noise
        val random = java.util.Random(seed)
        val x = FloatArray(1 * 144 * T) { random.nextGaussian().toFloat() }
        
        val n = maxOf(1, steps)
        val tg = FloatArray(n + 1)
        for (i in 0..n) {
            val u = i.toFloat() / n.toFloat()
            tg[i] = u + 0.0f * (cos(PI / 2 * u).toFloat() - 1f + u)
        }

        var currentX = x
        for (i in 0 until n) {
            val tArr = floatArrayOf(tg[i])
            val tTensor = OnnxTensor.createTensor(env, tArr)
            val xTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(currentX), longArrayOf(1, 144, T.toLong()))

            val veOutputs = veSession.run(mapOf(
                "x" to xTensor,
                "t" to tTensor,
                "ctx" to textOutputs[0],
                "ctx_mask" to maskTensor,
                "spk" to spkTensor,
                "style" to styleTensor
            ))
            val v = veOutputs[0].value as Array<Array<FloatArray>>
            veOutputs.close()

            if (cfg > 0f) {
                val nullStyleTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(nullStyle), longArrayOf(1, 50, 256))
                val nullSpkTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(nullSpk), longArrayOf(1, 192))
                val nullCtxTensor = OnnxTensor.createTensor(env, nullCtx)
                val nullMaskTensor = OnnxTensor.createTensor(env, nullMask)

                val vuOutputs = veSession.run(mapOf(
                    "x" to xTensor,
                    "t" to tTensor,
                    "ctx" to nullCtxTensor,
                    "ctx_mask" to nullMaskTensor,
                    "spk" to nullSpkTensor,
                    "style" to nullStyleTensor
                ))
                val vu = vuOutputs[0].value as Array<Array<FloatArray>>
                vuOutputs.close()

                val dt = tg[i + 1] - tg[i]
                for (b in 0 until 1) {
                    for (c in 0 until 144) {
                        for (time in 0 until T) {
                            val vVal = v[b][c][time]
                            val vuVal = vu[b][c][time]
                            val blendedV = vuVal + cfg * (vVal - vuVal)
                            currentX[c * T + time] += dt * blendedV
                        }
                    }
                }
                nullStyleTensor.close()
                nullSpkTensor.close()
                nullCtxTensor.close()
                nullMaskTensor.close()
            } else {
                val dt = tg[i + 1] - tg[i]
                for (c in 0 until 144) {
                    for (time in 0 until T) {
                        currentX[c * T + time] += dt * v[0][c][time]
                    }
                }
            }
            tTensor.close()
            xTensor.close()
        }

        val finalXTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(currentX), longArrayOf(1, 144, T.toLong()))
        val decOutputs = decSession.run(mapOf("x" to finalXTensor))
        val wavBatch = decOutputs[0].value as Array<Array<FloatArray>>
        decOutputs.close()
        finalXTensor.close()
        idsTensor.close()
        styleTensor.close()
        spkTensor.close()
        maskTensor.close()

        return wavBatch[0][0]
    }

    fun release() {
        runCatching {
            textSession.close()
            durSession.close()
            veSession.close()
            decSession.close()
        }
    }
}
