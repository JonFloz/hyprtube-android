#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "lame/lame.h"

JNIEXPORT jlong JNICALL
Java_dev_jon_hyprtube_download_LameEncoder_nativeInit(
    JNIEnv *env,
    jobject thiz,
    jint sampleRate,
    jint channels,
    jint bitrateKbps,
    jint vbrQuality
) {
    (void)env;
    (void)thiz;

    lame_global_flags *gfp = lame_init();
    if (!gfp) return 0;

    lame_set_in_samplerate(gfp, sampleRate);
    // Let LAME choose the nearest valid MPEG output sample rate automatically (prevents init failure on non-standard rates)
    lame_set_out_samplerate(gfp, 0);
    lame_set_num_channels(gfp, channels);
    lame_set_mode(gfp, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_quality(gfp, 2); // High quality fast encoding

    if (vbrQuality >= 0 && vbrQuality <= 9) {
        // Pure VBR mode (e.g. V0 ~245 kbps average)
        lame_set_VBR(gfp, vbr_default);
        lame_set_VBR_q(gfp, vbrQuality);
        lame_set_VBR_quality(gfp, (float)vbrQuality);
        lame_set_VBR_min_bitrate_kbps(gfp, 32);
        lame_set_VBR_max_bitrate_kbps(gfp, 320);
        lame_set_bWriteVbrTag(gfp, 1);
    } else if (vbrQuality == -2) {
        // Average Bitrate (ABR) mode for non-standard MPEG-1 bitrates like 240 kbps
        int targetAbr = (bitrateKbps >= 64 && bitrateKbps <= 320) ? bitrateKbps : 240;
        lame_set_VBR(gfp, vbr_abr);
        lame_set_VBR_mean_bitrate_kbps(gfp, targetAbr);
        lame_set_VBR_min_bitrate_kbps(gfp, 32);
        lame_set_VBR_max_bitrate_kbps(gfp, 320);
        lame_set_bWriteVbrTag(gfp, 1);
    } else {
        // Constant Bitrate (CBR) mode for standard bitrates (320/256/192/128 kbps)
        lame_set_VBR(gfp, vbr_off);
        lame_set_brate(gfp, bitrateKbps > 0 ? bitrateKbps : 192);
        lame_set_bWriteVbrTag(gfp, 0);
    }

    // We write our own UTF-16 + APIC JPEG ID3v2.3 header in pure Kotlin
    lame_set_write_id3tag_automatic(gfp, 0);

    if (lame_init_params(gfp) < 0) {
        lame_close(gfp);
        return 0;
    }
    return (jlong)(intptr_t)gfp;
}

JNIEXPORT jint JNICALL
Java_dev_jon_hyprtube_download_LameEncoder_nativeEncodeInterleaved(
    JNIEnv *env,
    jobject thiz,
    jlong handle,
    jshortArray pcmArray,
    jint numSamplesPerChannel,
    jint channels,
    jbyteArray outMp3Array
) {
    (void)thiz;
    lame_global_flags *gfp = (lame_global_flags *)(intptr_t)handle;
    if (!gfp || numSamplesPerChannel <= 0) return 0;

    jshort *pcm = (*env)->GetShortArrayElements(env, pcmArray, NULL);
    jbyte *mp3 = (*env)->GetByteArrayElements(env, outMp3Array, NULL);
    jsize mp3Size = (*env)->GetArrayLength(env, outMp3Array);

    int encoded;
    if (channels == 1) {
        encoded = lame_encode_buffer(
            gfp,
            pcm,
            pcm,
            numSamplesPerChannel,
            (unsigned char *)mp3,
            mp3Size
        );
    } else {
        encoded = lame_encode_buffer_interleaved(
            gfp,
            pcm,
            numSamplesPerChannel,
            (unsigned char *)mp3,
            mp3Size
        );
    }

    (*env)->ReleaseShortArrayElements(env, pcmArray, pcm, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, outMp3Array, mp3, 0);
    return encoded;
}

JNIEXPORT jint JNICALL
Java_dev_jon_hyprtube_download_LameEncoder_nativeFlush(
    JNIEnv *env,
    jobject thiz,
    jlong handle,
    jbyteArray outMp3Array
) {
    (void)thiz;
    lame_global_flags *gfp = (lame_global_flags *)(intptr_t)handle;
    if (!gfp) return 0;

    jbyte *mp3 = (*env)->GetByteArrayElements(env, outMp3Array, NULL);
    jsize mp3Size = (*env)->GetArrayLength(env, outMp3Array);
    int encoded = lame_encode_flush(gfp, (unsigned char *)mp3, mp3Size);
    (*env)->ReleaseByteArrayElements(env, outMp3Array, mp3, 0);
    return encoded;
}

JNIEXPORT jint JNICALL
Java_dev_jon_hyprtube_download_LameEncoder_nativeGetLameTagFrame(
    JNIEnv *env,
    jobject thiz,
    jlong handle,
    jbyteArray outBufArray
) {
    (void)thiz;
    lame_global_flags *gfp = (lame_global_flags *)(intptr_t)handle;
    if (!gfp || !outBufArray) return 0;

    jsize cap = (*env)->GetArrayLength(env, outBufArray);
    if (cap <= 0) return 0;

    jbyte *buf = (*env)->GetByteArrayElements(env, outBufArray, NULL);
    size_t written = lame_get_lametag_frame(gfp, (unsigned char *)buf, (size_t)cap);
    (*env)->ReleaseByteArrayElements(env, outBufArray, buf, 0);
    if (written > (size_t)cap) {
        return 0;
    }
    return (jint)written;
}

JNIEXPORT void JNICALL
Java_dev_jon_hyprtube_download_LameEncoder_nativeClose(
    JNIEnv *env,
    jobject thiz,
    jlong handle
) {
    (void)env;
    (void)thiz;
    lame_global_flags *gfp = (lame_global_flags *)(intptr_t)handle;
    if (gfp) {
        lame_close(gfp);
    }
}
