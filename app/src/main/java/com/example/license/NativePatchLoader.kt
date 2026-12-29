package com.example.license

import com.example.basepatch.BasePatchCoordinator
import com.example.basepatch.BasePatchSlots
import com.example.data.logs.AppLogStore
import java.io.File

/**
 * One native renderer per process. The coordinator selects the verified local
 * generation at startup; this loader never resolves a network path, and never
 * replaces a library already mapped into the VM.
 */
internal object NativePatchLoader {
    private const val KEY_UI_ID = BasePatchSlots.KEY_UI

    @Volatile
    internal var loadedKeyUiPatch: File? = null
        private set

    fun loadKeyUi(probe: (patched: Boolean) -> Boolean): Boolean {
        val result = loadOnce(
            select = { BasePatchCoordinator.verifiedNativeFile(KEY_UI_ID) },
            loadPatch = { System.load(it.absolutePath) },
            loadInstalled = { System.loadLibrary("key_ui") },
            probe = probe,
            reportLoaded = { BasePatchCoordinator.reportNativeLoaded(KEY_UI_ID) },
            reject = { BasePatchCoordinator.rejectNative(KEY_UI_ID) },
            warn = { AppLogStore.warn("activation", it) }
        )
        loadedKeyUiPatch = result.loadedPatch
        return result.available
    }

    /** Called only after a renderer that passed the initial probe fails while
     * in actual use. The mapped library remains untouched until process exit. */
    fun rejectLoadedKeyUiPatch() {
        if (loadedKeyUiPatch != null) runCatching {
            BasePatchCoordinator.rejectNative(KEY_UI_ID)
        }.onFailure {
            AppLogStore.warn("activation", "Não foi possível registrar a rejeição da correção local")
        }
    }

    internal data class Result(val available: Boolean, val loadedPatch: File?)

    /** Only for this process's first, lazy renderer load. Selection itself is
     * restricted to the registered key-ui slot by [loadKeyUi]. */
    internal fun loadOnce(
        select: () -> File?,
        loadPatch: (File) -> Unit,
        loadInstalled: () -> Unit,
        probe: (Boolean) -> Boolean,
        reportLoaded: () -> Unit,
        reject: () -> Unit,
        warn: (String) -> Unit = {}
    ): Result {
        val patch = runCatching(select).getOrElse {
            warn("Não foi possível consultar a correção da interface; usando a biblioteca instalada")
            null
        }

        val available = try {
            if (patch == null) loadInstalled() else loadPatch(patch)
            probe(patch != null)
        } catch (failure: Throwable) {
            warn("Interface nativa indisponível: ${failure.javaClass.simpleName}; usando a interface alternativa")
            false
        }
        if (!available) {
            // A failed dynamic linker/JNI probe may already have mapped code.
            // Never load the installed .so as a second copy in this process.
            // Compose is the existing local fallback; the coordinator rejects
            // the failing generation for the next process.
            if (patch != null) runCatching(reject).onFailure {
                warn("Não foi possível registrar a rejeição da correção local")
            }
            return Result(false, null)
        }
        if (patch != null) runCatching(reportLoaded).onFailure {
            warn("Não foi possível registrar a correção local carregada")
        }
        return Result(true, patch)
    }
}
