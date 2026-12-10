package com.osstudio.tahir.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.osstudio.tahir.model.AgentMode
import com.osstudio.tahir.model.StudioSettings
import com.osstudio.tahir.model.StudioThemeMode
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecurePrefs(context: Context) {

    private val prefs = context.getSharedPreferences("os_forge_studio_v3_prefs", Context.MODE_PRIVATE)
    private val keyAlias = "OsStudioV3Key"

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(keyAlias)) {
                (ks.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
            } else {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                val spec = KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                generator.init(spec)
                generator.generateKey()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val key = getOrCreateKey() ?: return plain
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            "ENC:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            plain
        }
    }

    private fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith("ENC:")) return stored
        return try {
            val key = getOrCreateKey() ?: return ""
            val combined = Base64.decode(stored.removePrefix("ENC:"), Base64.NO_WRAP)
            val iv = combined.copyOfRange(0, 12)
            val data = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun loadSettings(): StudioSettings {
        val themeName = prefs.getString("theme_mode", StudioThemeMode.BLACK_NEON.name) ?: StudioThemeMode.BLACK_NEON.name
        val agentName = prefs.getString("agent_mode", AgentMode.TURBO.name) ?: AgentMode.TURBO.name
        return StudioSettings(
            setupCompleted = prefs.getBoolean("setup_completed", false),
            githubToken = decrypt(prefs.getString("gh_token", "") ?: ""),
            githubUsername = prefs.getString("gh_user", "") ?: "",
            themeMode = runCatching { StudioThemeMode.valueOf(themeName) }.getOrDefault(StudioThemeMode.BLACK_NEON),
            agentMode = runCatching { AgentMode.valueOf(agentName) }.getOrDefault(AgentMode.TURBO),
            agentLanguageCode = prefs.getString("agent_lang", "en") ?: "en",
            releaseBuild = prefs.getBoolean("release_build", false),
            autoVersionBump = prefs.getBoolean("auto_bump", false),
            privateRepos = prefs.getBoolean("private_repos", true),
            keystoreBase64 = decrypt(prefs.getString("ks_b64", "") ?: ""),
            keystoreAlias = prefs.getString("ks_alias", "") ?: "",
            updateRepo = prefs.getString("update_repo", "tahirsiddique4188-arch/OsStudio") ?: "tahirsiddique4188-arch/OsStudio",
            buildAabBundle = prefs.getBoolean("build_aab", false),
            enableR8Shrink = prefs.getBoolean("enable_r8", false)
        )
    }

    fun saveSettings(settings: StudioSettings) {
        prefs.edit()
            .putBoolean("setup_completed", settings.setupCompleted)
            .putString("gh_token", encrypt(settings.githubToken.trim()))
            .putString("gh_user", settings.githubUsername.trim())
            .putString("theme_mode", settings.themeMode.name)
            .putString("agent_mode", settings.agentMode.name)
            .putString("agent_lang", settings.agentLanguageCode)
            .putBoolean("release_build", settings.releaseBuild)
            .putBoolean("auto_bump", settings.autoVersionBump)
            .putBoolean("private_repos", settings.privateRepos)
            .putString("ks_b64", encrypt(settings.keystoreBase64.trim()))
            .putString("ks_alias", settings.keystoreAlias.trim())
            .putString("update_repo", settings.updateRepo.trim().ifEmpty { "tahirsiddique4188-arch/OsStudio" })
            .putBoolean("build_aab", settings.buildAabBundle)
            .putBoolean("enable_r8", settings.enableR8Shrink)
            .apply()
    }
}
