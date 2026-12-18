package com.localhub.app.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 隐私空间的本机 PIN 门禁。
 *
 * 这里是“隐藏/隔离”而不是文件加密：PIN 只用于阻止普通界面直接打开，
 * 能拿到应用私有目录的人仍然可以读到文件。需要真加密时应另做加密容器。
 */
object PrivacyManager {
    private const val FILE = "hub_privacy"
    private const val SALT = "pin_salt"
    private const val HASH = "pin_hash"
    private const val ITERATIONS = 60_000

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    @Volatile private var unlocked = false

    fun init(context: Context) {
        if (prefs != null) return
        appContext = context.applicationContext
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    fun hasPin(): Boolean = prefs?.let {
        !it.getString(SALT, null).isNullOrBlank() && !it.getString(HASH, null).isNullOrBlank()
    } == true

    fun isUnlocked(): Boolean = unlocked

    fun lock() { unlocked = false }

    fun setPin(pin: String): Result<Unit> = runCatching {
        require(pin.length in 4..12) { "PIN 需要 4–12 位" }
        val p = prefs ?: error("隐私设置未初始化")
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        p.edit().putString(SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(HASH, Base64.encodeToString(hash, Base64.NO_WRAP)).apply()
        unlocked = true
    }

    fun verify(pin: String): Boolean = runCatching {
        val p = prefs ?: return@runCatching false
        val salt = Base64.decode(p.getString(SALT, null) ?: return@runCatching false, Base64.NO_WRAP)
        val expected = Base64.decode(p.getString(HASH, null) ?: return@runCatching false, Base64.NO_WRAP)
        val actual = derive(pin, salt)
        val ok = MessageDigest.isEqual(expected, actual)
        if (ok) unlocked = true
        ok
    }.getOrDefault(false)

    fun privateDir(): File? = appContext?.let { File(it.filesDir, "private_vault").apply { mkdirs() } }

    fun moveIntoVault(file: File): File? = runCatching {
        if (!file.exists() || !file.isFile) return@runCatching null
        val dir = privateDir() ?: return@runCatching null
        val target = uniqueFile(dir, file.name)
        file.copyTo(target, overwrite = false)
        if (target.length() != file.length()) {
            target.delete()
            return@runCatching null
        }
        if (!file.delete()) {
            target.delete()
            return@runCatching null
        }
        target
    }.getOrNull()

    fun moveOutOfVault(file: File, targetDir: File): File? = runCatching {
        if (!file.exists() || !file.isFile) return@runCatching null
        targetDir.mkdirs()
        val target = uniqueFile(targetDir, file.name)
        file.copyTo(target, overwrite = false)
        if (target.length() != file.length()) {
            target.delete()
            return@runCatching null
        }
        if (!file.delete()) {
            target.delete()
            return@runCatching null
        }
        target
    }.getOrNull()

    private fun uniqueFile(dir: File, name: String): File {
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isBlank()) "" else ".$it" }
        var candidate = File(dir, name)
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base($i)$ext")
            i++
        }
        return candidate
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
