package com.mmjang.ankihelper.data.ai.asr;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.Arrays;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;

/**
 * Whisper 识别用的 ONNX 张量辅助工具（源自 RTranslator，去掉 Guava 依赖）。
 */
final class WhisperTensorUtils {

    private WhisperTensorUtils() {
    }

    static OnnxTensor createIntTensor(OrtEnvironment env, int[] data, long[] shape) throws OrtException {
        long[] longData = Arrays.stream(data).mapToLong(i -> i).toArray();
        return OnnxTensor.createTensor(env, LongBuffer.wrap(longData), shape);
    }

    static OnnxTensor createInt32Tensor(OrtEnvironment env, int[] data, long[] shape) throws OrtException {
        return OnnxTensor.createTensor(env, IntBuffer.wrap(data), shape);
    }

    static OnnxTensor createFloatTensor(OrtEnvironment env, float[] data, long[] shape) throws OrtException {
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape);
    }

    static long[] tensorShape(long... dims) {
        return Arrays.copyOf(dims, dims.length);
    }

    /**
     * 创建全 0 的 float 张量（直接缓冲区，避免拷贝）。
     */
    static OnnxTensor createFloatTensorWithSingleValue(OrtEnvironment env, float value, long[] shape) throws OrtException {
        long flatLength = shape[0];
        for (int i = 1; i < shape.length; i++) {
            flatLength *= shape[i];
        }
        FloatBuffer buffer;
        if (value != 0) {
            float[] array = new float[(int) flatLength];
            Arrays.fill(array, value);
            buffer = FloatBuffer.wrap(array);
        } else {
            buffer = ByteBuffer.allocateDirect((int) (flatLength * 4)).asFloatBuffer();
        }
        return OnnxTensor.createTensor(env, buffer, shape);
    }

    /**
     * 把 int 数组转成 encoder 可用的 64bit 长整型张量（形状 {1, len}）。
     */
    static OnnxTensor convertIntArrayToTensor(OrtEnvironment env, int[] intArray) throws OrtException {
        long[] longArray = Arrays.stream(intArray).mapToLong(i -> i).toArray();
        long[] shape = {1, intArray.length};
        return OnnxTensor.createTensor(env, LongBuffer.wrap(longArray), shape);
    }
}
