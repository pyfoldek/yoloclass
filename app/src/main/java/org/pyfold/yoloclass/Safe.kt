package org.pyfold.yoloclass

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Everything about the person lies here, encrypted with AES-256-GCM.
 * The key of the files is itself locked with a key that never leaves the secure hardware of the phone.
 */
object Safe {
    private const val ALIAS = "yoloclass"
    private lateinit var dir: File
    private var key: SecretKeySpec? = null

    fun start(context: Context) { dir = File(context.filesDir, "box") }

    private fun hard(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
            )
            generateKey()
        }
    }

    private fun lock(k: SecretKey, plain: ByteArray, name: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k); updateAAD(name) }
        return c.iv + c.doFinal(plain)
    }

    private fun unlock(k: SecretKey, sealed: ByteArray, name: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, sealed, 0, 12)); updateAAD(name) }
        return c.doFinal(sealed, 12, sealed.size - 12)
    }

    @Synchronized
    private fun key(): SecretKeySpec {
        key?.let { return it }
        dir.mkdirs()
        val f = File(dir, "key")
        val raw = if (f.exists()) runCatching { unlock(hard(), f.readBytes(), "key".toByteArray()) }.getOrNull() else null
        // a key that can't be opened makes the old files useless: they are only a copy of what the site has
        val bytes = raw ?: ByteArray(32).also {
            SecureRandom().nextBytes(it)
            dir.listFiles()?.forEach { old -> old.delete() }
            put(f, lock(hard(), it, "key".toByteArray()))
        }
        return SecretKeySpec(bytes, "AES").also { key = it }
    }

    private fun put(f: File, bytes: ByteArray) {
        val t = File(f.path + ".new")
        t.writeBytes(bytes)
        t.renameTo(f)
    }

    /** The names of the files tell nothing either. */
    private fun file(name: String) = File(dir, MessageDigest.getInstance("SHA-256").digest(name.toByteArray()).take(16).joinToString("") { "%02x".format(it) })

    @Synchronized
    fun read(name: String): String? = runCatching {
        val f = file(name)
        if (f.exists()) String(unlock(key(), f.readBytes(), name.toByteArray())) else null
    }.onFailure { Log.w("yoloclass", "box", it) }.getOrNull()

    @Synchronized
    fun write(name: String, text: String) {
        runCatching { val k = key(); put(file(name), lock(k, text.toByteArray(), name.toByteArray())) }.onFailure { Log.w("yoloclass", "box", it) }
    }

    @Synchronized
    fun wipe() {
        dir.deleteRecursively()
        key = null
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }
}
