package com.chessvision.lab

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal enum class HistoryStatus { SIGNED_IN, SIGNED_OUT, SAVED, QUEUED, OFFLINE, NEEDS_SIGN_IN, CONFIRMATION_REQUIRED, FAILED }
internal class PracticeHistorySync(context: Context, publishableKey: String) : AutoCloseable {
    private val app = context.applicationContext
    private val disk = HistoryDisk(app)
    private val client = HistoryProtocol(publishableKey)
    private val cm = app.getSystemService(ConnectivityManager::class.java)
    private val events = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)
    private var retries = 0
    private val pendingRetry = Runnable { sync() }
    private val listener = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) sync()
        }
    }

    init {
        try { cm?.registerDefaultNetworkCallback(listener) } catch (_: SecurityException) { }
        sync()
    }
    /** A stored session may still require re-authentication. Never reveals credentials. */
    fun signedIn(): Boolean = disk.hasSession()

    fun signIn(email: String, password: String, onDone: (HistoryStatus) -> Unit) = authChange(onDone) auth@{
        if (!connected()) return@auth HistoryStatus.OFFLINE
        val session = client.signIn(email,password)
        disk.save(session)
        // A legitimate sign-in must succeed even if an older queued upload cannot.
        events.post { if (!closed.get()) sync() }
        HistoryStatus.SIGNED_IN
    }
    fun signUp(email: String, password: String, onDone: (HistoryStatus) -> Unit) = authChange(onDone) auth@{
        if (!connected()) return@auth HistoryStatus.OFFLINE
        val session=client.signUp(email,password) ?: return@auth HistoryStatus.CONFIRMATION_REQUIRED
        disk.save(session)
        events.post { if (!closed.get()) sync() }
        HistoryStatus.SIGNED_IN
    }
    fun signOut(onDone: (HistoryStatus) -> Unit = {}) = authChange(onDone) {
        val session = try { disk.session() } catch (_: Exception) { null }
        disk.clearSession()
        // Clear local access first. Sign-out revokes this refresh token when the server is reachable.
        if (session != null && connected()) try { client.signOut(session) } catch (_: Exception) { }
        HistoryStatus.SIGNED_OUT
    }
    fun enqueueIfConnected(game: FinishedPractice, engineVersion: String, onDone: (HistoryStatus) -> Unit = {}) {
        if (!connected()) {
            events.post { if (!closed.get()) onDone(HistoryStatus.OFFLINE) }
            return
        }
        val acceptedEpoch=authEpoch.get()
        if (authChanging.get() || !signedIn()) {
            events.post { if (!closed.get()) onDone(HistoryStatus.NEEDS_SIGN_IN) }
            return
        }
        dispatch(onDone) {
            if (authChanging.get() || authEpoch.get()!=acceptedEpoch) return@dispatch HistoryStatus.NEEDS_SIGN_IN
            val session = currentSession() ?: return@dispatch HistoryStatus.NEEDS_SIGN_IN
            disk.enqueue(session.owner,game.id,HistoryProtocol.payload(game,engineVersion))
            drain(session, game.id)
        }
    }
    fun sync(onDone: (HistoryStatus) -> Unit = {}) { dispatch(onDone) {
        if (!connected()) return@dispatch HistoryStatus.OFFLINE
        val session = currentSession() ?: return@dispatch HistoryStatus.NEEDS_SIGN_IN
        drain(session,null)
    } }

    private fun connected(): Boolean = try {
        cm?.getNetworkCapabilities(cm.activeNetwork)?.let {
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } == true
    } catch (_: SecurityException) { false }

    private fun currentSession(): HistorySession? = try {
        disk.session()
    } catch (_: Exception) {
        disk.clearSession()
        null
    }
    private fun refresh(s:HistorySession):HistorySession? = try {
        client.refresh(s).also { disk.save(it) }
    } catch (e:HistoryRequestFailure) {
        if (e.status !in setOf(400,401,403,422)) throw e
        disk.clearSession()
        null
    }

    private fun drain(initial: HistorySession, preferred: String?): HistoryStatus {
        if (!connected()) return if (preferred == null) HistoryStatus.OFFLINE else HistoryStatus.QUEUED
        val queued = disk.pending(initial.owner).sortedBy { it.name != preferred }
        if (queued.isEmpty()) return HistoryStatus.SIGNED_IN
        var session = initial
        var preferredSaved = false
        for (entry in queued) {
            if (!connected()) return if (preferredSaved) HistoryStatus.SAVED else HistoryStatus.QUEUED
            try {
                if (session.expiresAt <= System.currentTimeMillis()/1000L + 60L) session=refresh(session)
                    ?: return if (preferredSaved) HistoryStatus.SAVED else HistoryStatus.NEEDS_SIGN_IN
                val payload=entry.readText(Charsets.UTF_8)
                try { client.upload(session,initial.owner,payload) } catch (e: HistoryRequestFailure) {
                    if (e.status != 401) throw e
                    session=refresh(session) ?: return if (preferredSaved) HistoryStatus.SAVED else HistoryStatus.NEEDS_SIGN_IN
                    client.upload(session,initial.owner,payload)
                }
                // Duplicate insert also gets 2xx. A failed local deletion remains safe to retry.
                if (!entry.delete()) return if (preferredSaved || entry.name==preferred) HistoryStatus.SAVED else HistoryStatus.QUEUED
                if (entry.name==preferred) preferredSaved=true
            } catch (e: HistoryRequestFailure) {
                if (preferredSaved) return HistoryStatus.SAVED
                return if (e.status==408 || e.status==429 || e.status>=500) HistoryStatus.QUEUED else HistoryStatus.FAILED
            } catch (_: java.io.IOException) {
                return if (preferredSaved) HistoryStatus.SAVED else HistoryStatus.QUEUED
            }
        }
        return HistoryStatus.SAVED
    }

    private fun authChange(onDone: (HistoryStatus) -> Unit, run: () -> HistoryStatus) {
        if (closed.get()) return
        if (!authChanging.compareAndSet(false,true)) {
            events.post { if (!closed.get()) onDone(HistoryStatus.FAILED) }
            return
        }
        authEpoch.incrementAndGet()
        if (!dispatch(onDone) { try { run() } finally { authChanging.set(false) } }) authChanging.set(false)
    }
    private fun dispatch(onDone: (HistoryStatus) -> Unit, run: () -> HistoryStatus): Boolean {
        if (closed.get()) return false
        executor.execute {
            val status = try { run() } catch (_: Exception) { HistoryStatus.FAILED }
            events.post {
                if (closed.get()) return@post
                if (status == HistoryStatus.QUEUED && connected() && retries < 3) {
                    events.removeCallbacks(pendingRetry)
                    val delay=10_000L shl retries++
                    events.postDelayed(pendingRetry,delay)
                } else if (status == HistoryStatus.SAVED || status == HistoryStatus.SIGNED_OUT || status == HistoryStatus.SIGNED_IN) {
                    retries=0
                    events.removeCallbacks(pendingRetry)
                }
                onDone(status)
            }
        }
        return true
    }
    override fun close() {
        if (!closed.compareAndSet(false,true)) return
        events.removeCallbacks(pendingRetry)
        try { cm?.unregisterNetworkCallback(listener) } catch (_: RuntimeException) { }
    }
    companion object {
        // One serial worker across Activity recreation, including single-flight token refresh.
        private val executor=Executors.newSingleThreadExecutor()
        private val authChanging=AtomicBoolean(false)
        private val authEpoch=AtomicLong()
    }
}

private class HistoryDisk(context: Context) {
    private val home=File(context.noBackupFilesDir,"studio_practice_history_v1")
    private val vault=AtomicFile(File(home,"session"))
    fun hasSession():Boolean=vault.baseFile.isFile
    private fun key(): SecretKey {
        val name="studio_practice_history_token_v1"
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(name,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(name,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generateKey()
        }
    }
    fun save(s: HistorySession) {
        val text=JSONObject().put("owner",s.owner).put("access",s.access)
            .put("refresh",s.refresh).put("expires",s.expiresAt).toString()
        val c=Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE,key()) }
        val encrypted=c.doFinal(text.toByteArray(Charsets.UTF_8))
        val data=ByteBuffer.allocate(1+c.iv.size+encrypted.size).put(c.iv.size.toByte()).put(c.iv).put(encrypted).array()
        write(vault,data)
    }
    fun session(): HistorySession? {
        if (!hasSession()) return null
        val b=ByteBuffer.wrap(vault.readFully())
        val n=b.get().toInt()
        check(n==12 && b.remaining()>n+16)
        val iv=ByteArray(n); b.get(iv)
        val encrypted=ByteArray(b.remaining());b.get(encrypted)
        val c=Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv)) }
        val j=JSONObject(String(c.doFinal(encrypted),Charsets.UTF_8))
        return HistorySession(j.getString("owner"),j.getString("access"),j.getString("refresh"),j.getLong("expires"))
    }
    fun clearSession() { vault.delete() }
    private fun ownerDirectory(id: String): File {
        require(UUID.fromString(id).toString() == id)
        return File(home,"owner-$id")
    }
    fun pending(owner: String): List<File> = ownerDirectory(owner).listFiles().orEmpty().filter { f ->
        f.isFile && runCatching { UUID.fromString(f.name).toString() == f.name }.getOrDefault(false)
    }.sortedBy { it.lastModified() }
    fun enqueue(owner:String,id:String,payload:String) {
        require(UUID.fromString(id).toString()==id)
        val dir=ownerDirectory(owner)
        val out=AtomicFile(File(dir,id))
        if (out.baseFile.exists()) return
        check(pending(owner).size<256)
        write(out,payload.toByteArray(Charsets.UTF_8))
    }
    private fun write(file:AtomicFile,data:ByteArray) {
        val dir=checkNotNull(file.baseFile.parentFile)
        check(dir.isDirectory || dir.mkdirs())
        val out=file.startWrite()
        try { out.write(data); file.finishWrite(out) } catch (e:Exception) { file.failWrite(out); throw e }
    }
}
