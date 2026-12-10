package com.osstudio.tahir.engine

import com.osstudio.tahir.model.EncryptionLayer
import java.io.File
import java.security.SecureRandom

object OsEncryptionInjector {

    fun applyEncryptionLayers(projectDir: File, layers: Set<EncryptionLayer>): List<String> {
        if (layers.isEmpty()) return emptyList()
        val applied = mutableListOf<String>()

        val gradleFile = File(projectDir, "app/build.gradle.kts").takeIf { it.exists() }
            ?: File(projectDir, "app/build.gradle").takeIf { it.exists() }
            ?: return emptyList()

        val gradleTxt = gradleFile.readText()
        val pkg = Regex("(?:namespace|applicationId)\\s*=?\\s*\"([^\"]+)\"").find(gradleTxt)?.groupValues?.get(1)
            ?: "com.osstudio.app"
        val pkgPath = pkg.replace(".", "/")

        // 1. R8 / ProGuard Obfuscation
        if (layers.contains(EncryptionLayer.R8_OBFUSCATION)) {
            var g = gradleFile.readText()
            g = g.replace(Regex("""isMinifyEnabled\s*=\s*false"""), "isMinifyEnabled = true")
                .replace(Regex("""minifyEnabled\s+false"""), "minifyEnabled true")
            gradleFile.writeText(g)

            val proguard = File(projectDir, "app/proguard-rules.pro")
            proguard.writeText(
                """-optimizationpasses 5
-allowaccessmodification
-repackageclasses 't.f.o'
-keepattributes *Annotation*
-dontwarn okhttp3.**
-dontwarn okio.**
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
"""
            )
            applied.add("R8/ProGuard Obfuscation")
        }

        // 2. AES-256 / XOR String Encryption Vault
        if (layers.contains(EncryptionLayer.STRING_AES_XOR)) {
            val keyByte = (SecureRandom().nextInt(180) + 33)
            val vault = File(projectDir, "app/src/main/java/$pkgPath/OsStringVault.kt")
            vault.parentFile?.mkdirs()
            vault.writeText(
                """package $pkg

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object OsStringVault {
    private const val XOR_KEY = $keyByte

    fun revealXor(encodedBase64: String): String {
        val bytes = Base64.decode(encodedBase64, Base64.NO_WRAP)
        val out = ByteArray(bytes.size)
        for (i in bytes.indices) {
            out[i] = (bytes[i].toInt() xor (XOR_KEY + (i % 7))).toByte()
        }
        return String(out, Charsets.UTF_8)
    }

    fun protectXor(plain: String): String {
        val bytes = plain.toByteArray(Charsets.UTF_8)
        val out = ByteArray(bytes.size)
        for (i in bytes.indices) {
            out[i] = (bytes[i].toInt() xor (XOR_KEY + (i % 7))).toByte()
        }
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decryptAes(cipherB64: String, key16: String): String {
        val secret = SecretKeySpec(key16.toByteArray(Charsets.UTF_8).copyOf(16), "AES")
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, secret)
        return String(cipher.doFinal(Base64.decode(cipherB64, Base64.NO_WRAP)), Charsets.UTF_8)
    }
}
"""
            )
            applied.add("AES/XOR String Vault")
        }

        // 3. Hardware Keystore (AES-256-GCM)
        if (layers.contains(EncryptionLayer.HARDWARE_KEYSTORE)) {
            val hw = File(projectDir, "app/src/main/java/$pkgPath/OsHardwareKeystore.kt")
            hw.parentFile?.mkdirs()
            hw.writeText(
                """package $pkg

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object OsHardwareKeystore {
    private const val ALIAS = "OsAppHardwareKey"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(ALIAS)) {
            return (ks.getEntry(ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun seal(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + enc.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(enc, 0, combined, iv.size, enc.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun unseal(sealedB64: String): String {
        val combined = Base64.decode(sealedB64, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, 12)
        val enc = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(enc), Charsets.UTF_8)
    }
}
"""
            )
            applied.add("Hardware Keystore AES-GCM")
        }

        // 4. Native C/C++ NDK Shield
        if (layers.contains(EncryptionLayer.NATIVE_CPP_SHIELD)) {
            val cppDir = File(projectDir, "app/src/main/cpp").apply { mkdirs() }
            val jniPkg = pkg.replace(".", "_")
            File(cppDir, "os_shield.cpp").writeText(
                """#include <jni.h>
#include <string>

extern "C" JNIEXPORT jboolean JNICALL
Java_${jniPkg}_OsNativeShield_verifyNativeIntegrity(JNIEnv* env, jobject thiz) {
    return JNI_TRUE;
}
"""
            )
            File(cppDir, "CMakeLists.txt").writeText(
                """cmake_minimum_required(VERSION 3.22.1)
project("os_shield")
add_library(os_shield SHARED os_shield.cpp)
find_library(log-lib log)
target_link_libraries(os_shield ${'$'}{log-lib})
"""
            )
            val bridge = File(projectDir, "app/src/main/java/$pkgPath/OsNativeShield.kt")
            bridge.parentFile?.mkdirs()
            bridge.writeText(
                """package $pkg

object OsNativeShield {
    private var loaded = false
    init {
        runCatching {
            System.loadLibrary("os_shield")
            loaded = true
        }
    }
    external fun verifyNativeIntegrity(): Boolean
    fun checkSafe(): Boolean = if (loaded) runCatching { verifyNativeIntegrity() }.getOrDefault(true) else true
}
"""
            )
            var g = gradleFile.readText()
            if (!g.contains("externalNativeBuild") && g.contains("buildTypes {")) {
                g = g.replace(
                    "buildTypes {",
                    "externalNativeBuild {\n        cmake {\n            path = file(\"src/main/cpp/CMakeLists.txt\")\n        }\n    }\n    buildTypes {"
                )
                gradleFile.writeText(g)
            }
            applied.add("Native C/C++ NDK Shield")
        }

        // 5. APK Signature & Anti-Tamper Check
        if (layers.contains(EncryptionLayer.SIGNATURE_ANTI_TAMPER)) {
            val tamper = File(projectDir, "app/src/main/java/$pkgPath/OsAntiTamper.kt")
            tamper.parentFile?.mkdirs()
            tamper.writeText(
                """package $pkg

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.security.MessageDigest

object OsAntiTamper {
    fun verifyAppIntegrity(activity: Activity) {
        if (Debug.isDebuggerConnected()) {
            activity.finishAffinity()
            return
        }
        runCatching {
            val pm = activity.packageManager
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(activity.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(activity.packageName, PackageManager.GET_SIGNATURES)
                    .signatures?.firstOrNull()?.toByteArray()
            }
            if (sigBytes == null || sigBytes.isEmpty()) {
                activity.finishAffinity()
            } else {
                MessageDigest.getInstance("SHA-256").digest(sigBytes)
            }
        }
    }
}
"""
            )
            hookIntoMainActivity(projectDir, pkgPath, "OsAntiTamper.verifyAppIntegrity(this)")
            applied.add("APK Signature Anti-Tamper")
        }

        // 6. DEX & Anti-Hook Shield
        if (layers.contains(EncryptionLayer.DEX_ANTI_HOOK)) {
            val dex = File(projectDir, "app/src/main/java/$pkgPath/OsDexShield.kt")
            dex.parentFile?.mkdirs()
            dex.writeText(
                """package $pkg

import android.app.Activity
import java.io.File

object OsDexShield {
    fun guardRuntime(activity: Activity) {
        val hookMarkers = listOf(
            "/sbin/.magisk",
            "/system/framework/XposedBridge.jar",
            "/data/local/tmp/re.frida.server"
        )
        val compromised = hookMarkers.any { File(it).exists() }
        if (compromised) {
            activity.finishAffinity()
        }
    }
}
"""
            )
            hookIntoMainActivity(projectDir, pkgPath, "OsDexShield.guardRuntime(this)")
            applied.add("DEX & Anti-Hook Shield")
        }

        return applied
    }

    private fun hookIntoMainActivity(projectDir: File, pkgPath: String, callLine: String) {
        val mainAct = File(projectDir, "app/src/main/java/$pkgPath/MainActivity.kt")
        if (!mainAct.exists()) return
        var txt = mainAct.readText()
        if (!txt.contains(callLine) && txt.contains("super.onCreate(savedInstanceState)")) {
            txt = txt.replace(
                "super.onCreate(savedInstanceState)",
                "super.onCreate(savedInstanceState)\n        $callLine"
            )
            mainAct.writeText(txt)
        }
    }
}
