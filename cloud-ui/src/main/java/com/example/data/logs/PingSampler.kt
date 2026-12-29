package com.example.data.logs

import com.example.data.database.PingDao
import com.example.data.database.PingSampleEntity
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Mede o tempo de handshake TCP até [HOST]:[PORT] (IP literal: sem DNS na medição).
 * É a latência do aparelho até esse servidor, NÃO a latência interna de uma partida de jogo.
 * Só roda com o app em primeiro plano; o histórico cobre apenas esses períodos.
 */
class PingSampler(private val dao: PingDao) {

    private var lastSampleAt = 0L

    /** Deve rodar dentro de repeatOnLifecycle(STARTED); cancelar a coroutine encerra a coleta. */
    suspend fun run() = sampleLoop(System::currentTimeMillis, ::delay, ::measureOnce)

    internal suspend fun sampleLoop(now: () -> Long, pause: suspend (Long) -> Unit, measure: () -> Int?) {
        prune(now())
        var sinceLastPrune = 0
        var available: Boolean? = null
        var insertFailed = false
        while (true) {
            val wait = INTERVAL_MS - (now() - lastSampleAt)
            if (wait > 0) pause(wait) // evita medição duplicada quando a tela é recriada
            val rtt = withContext(Dispatchers.IO) { measure() }
            val reachable = rtt != null
            if (!reachable && available != false)
                com.example.data.logs.AppLogStore.warn("network", "Medição de latência indisponível")
            else if (reachable && available == false)
                com.example.data.logs.AppLogStore.milestone("network", "Medição de latência restabelecida")
            available = reachable
            lastSampleAt = now()
            withContext(Dispatchers.IO) {
                try {
                    dao.insert(PingSampleEntity(timestamp = lastSampleAt, target = "$HOST:$PORT", rttMs = rtt))
                    insertFailed = false
                } catch (failure: RuntimeException) {
                    if (failure is CancellationException) throw failure
                    if (!insertFailed)
                        com.example.data.logs.AppLogStore.error("storage", "Falha ao salvar amostra de latência: ${failure.javaClass.simpleName}")
                    // Report once per outage. Never resubmit a possibly committed sample.
                    insertFailed = true
                }
            }
            if (++sinceLastPrune >= PRUNE_EVERY) {
                prune(now())
                sinceLastPrune = 0
            }
        }
    }

    private suspend fun prune(now: Long) = withContext(Dispatchers.IO) {
        try {
            dao.deleteOlderThan(now - RETENTION_MS)
        } catch (failure: RuntimeException) {
            if (failure is CancellationException) throw failure
            com.example.data.logs.AppLogStore.error("storage", "Falha ao limpar histórico de latência: ${failure.javaClass.simpleName}")
            // The next scheduled prune uses the same retention window.
        }
    }

    companion object {
        /** RTT em ms de uma medição avulsa (sem gravar no histórico), ou nulo se a conexão falhou/expirou. */
        fun measureOnce(): Int? = try {
            Socket().use { socket ->
                val t0 = System.nanoTime()
                socket.connect(InetSocketAddress(HOST, PORT), TIMEOUT_MS)
                ((System.nanoTime() - t0 + 500_000) / 1_000_000).toInt().coerceAtLeast(1)
            }
        } catch (_: IOException) {
            null
        }

        const val HOST = "1.1.1.1"
        const val PORT = 443
        const val RETENTION_MS = 4 * 24 * 60 * 60 * 1000L
        private const val TIMEOUT_MS = 3_000
        private const val INTERVAL_MS = 30_000L
        private const val PRUNE_EVERY = 120
    }
}
