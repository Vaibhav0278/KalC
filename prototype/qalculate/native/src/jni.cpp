// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
// JNI entry points for com.flickcalc.qprototype.Qalc. Text crosses as UTF-8 byte arrays,
// because JNI's own string functions use a different encoding.
#include <jni.h>

#include <string>

#include "engine.h"

namespace {

std::string text(JNIEnv *env, jbyteArray bytes) {
    std::string s(env->GetArrayLength(bytes), '\0');
    env->GetByteArrayRegion(bytes, 0, s.size(), reinterpret_cast<jbyte *>(&s[0]));
    return s;
}

jbyteArray bytes(JNIEnv *env, const std::string &s) {
    jbyteArray a = env->NewByteArray(s.size());
    if (a) env->SetByteArrayRegion(a, 0, s.size(), reinterpret_cast<const jbyte *>(s.data()));
    return a;
}

}  // namespace

extern "C" {

// Returns null on success, otherwise the error.
JNIEXPORT jbyteArray JNICALL
Java_com_flickcalc_qprototype_Qalc_nativeStart(JNIEnv *env, jobject, jbyteArray directory) {
    std::string error;
    return kalc::start(text(env, directory), error) ? nullptr : bytes(env, error);
}

// Returns { status, result, parsed, messages }.
JNIEXPORT jobjectArray JNICALL
Java_com_flickcalc_qprototype_Qalc_nativeEvaluate(JNIEnv *env, jobject, jbyteArray expression,
        jboolean degrees, jboolean exact, jint precision, jint milliseconds) {
    const kalc::Result r = kalc::evaluate(text(env, expression), degrees, exact, precision,
                                          milliseconds);
    const std::string parts[] = {std::to_string(r.status), r.result, r.parsed, r.messages};
    jobjectArray out = env->NewObjectArray(4, env->FindClass("[B"), nullptr);
    if (!out) return nullptr;
    for (int i = 0; i < 4; i++) {
        jbyteArray part = bytes(env, parts[i]);
        env->SetObjectArrayElement(out, i, part);
        env->DeleteLocalRef(part);
    }
    return out;
}

JNIEXPORT void JNICALL
Java_com_flickcalc_qprototype_Qalc_nativeCancel(JNIEnv *, jobject) {
    kalc::cancel();
}

}  // extern "C"
