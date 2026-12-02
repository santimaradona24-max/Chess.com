package com.chessvision.lab
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

internal class MaiaRuntime(file:File):AutoCloseable {
    private val env=OrtEnvironment.getEnvironment().also{it.setTelemetry(false)}
    private val session=OrtSession.SessionOptions().use{opts->
        opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1);env.createSession(file.absolutePath,opts)
    }
    init {
        if(session.inputNames!=setOf("tokens","self_elo","opponent_elo")||"move_logits" !in session.outputNames) {
            session.close();error("Modelo Maia incompatible")
        }
    }
    fun scores(fens:List<String>,legal:List<String>,profile:Int=1800):Map<String,Float> {
        val black=fens.last().split(' ')[1]=="b"
        val rating=longArrayOf(profile.toLong());val scalar=longArrayOf(1)
        OnnxTensor.createTensor(env,FloatBuffer.wrap(HybridPolicy.encode(fens)),longArrayOf(1,64,96)).use{tokens->
            OnnxTensor.createTensor(env,LongBuffer.wrap(rating),scalar).use{self->
                OnnxTensor.createTensor(env,LongBuffer.wrap(rating),scalar).use{opponent->
                    session.run(mapOf("tokens" to tokens,"self_elo" to self,"opponent_elo" to opponent),setOf("move_logits")).use{out->
                        @Suppress("UNCHECKED_CAST")
                        val logits=(out[0].value as Array<FloatArray>).single();require(logits.size==HybridPolicy.logitsSize)
                        return legal.associateWith{logits[HybridPolicy.index(it,black)]}
                    }
                }
            }
        }
    }
    override fun close()=session.close()
}
