package app.rucksage.nature

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

/** Bildmodell (ONNX, int8): rechnet aus einem Foto einen Vektor, 768 Zahlen bei BioCLIP 2, 384 bei Lite. */
class Encoder(modelPath: String, threads: Int) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String

    init {
        val opts = OrtSession.SessionOptions()
        opts.setIntraOpNumThreads(threads)
        opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        session = env.createSession(modelPath, opts)
        inputName = session.inputNames.first()
    }

    fun embed(pixels: FloatArray): FloatArray {
        val shape = longArrayOf(1, 3, Preprocess.SIZE.toLong(), Preprocess.SIZE.toLong())
        OnnxTensor.createTensor(env, FloatBuffer.wrap(pixels), shape).use { input ->
            session.run(mapOf(inputName to input)).use { result ->
                val out = result.get(0) as OnnxTensor
                val fb = out.floatBuffer
                val v = FloatArray(fb.remaining())
                fb.get(v)
                return v
            }
        }
    }

    override fun close() {
        session.close()
    }
}
