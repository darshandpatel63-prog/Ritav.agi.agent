package ai.ritav.agiagent.data

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tensai.llamakt.ChatMessage
import com.tensai.llamakt.LlamaEngine
import com.tensai.llamakt.SamplingParams
import com.tensai.llamakt.chat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Real, offline GGUF inference for Android.
 *
 * Models are selected by the user through the Storage Access Framework and copied into
 * noBackupFilesDir. No model is downloaded, no broad storage permission is requested, and
 * generation never sends prompt text to a server. CPU is deliberately the default backend;
 * GPU offload is not enabled until device-specific validation is available.
 */
object LocalGgufModelRuntime {
    private const val PREFS_NAME = "ritav_local_gguf_runtime"
    private const val KEY_ACTIVE_MODEL = "active_model_id"
    private const val MODEL_DIRECTORY = "gguf-models"
    private const val MAX_MODEL_BYTES = 12L * 1024L * 1024L * 1024L
    private const val STORAGE_RESERVE_BYTES = 96L * 1024L * 1024L
    private const val MAX_SYSTEM_PROMPT_CHARS = 12_000
    private const val MAX_HISTORY_MESSAGES = 12
    private const val MAX_HISTORY_MESSAGE_CHARS = 5_000
    private const val MAX_USER_MESSAGE_CHARS = 16_000
    private const val MAX_GENERATED_CHARS = 32_000

    private val engineMutex = Mutex()

    @Volatile
    private var engine: LlamaEngine? = null

    @Volatile
    private var loadedModelId: String? = null

    data class LocalGgufModelInfo(
        val id: String,
        val displayName: String,
        val architecture: String,
        val quantLabel: String,
        val parameterCount: Long,
        val contextLength: Long,
        val sizeBytes: Long,
        val importedAtMs: Long,
        val isSelected: Boolean,
        val isLoaded: Boolean
    ) {
        val sizeLabel: String
            get() = when {
                sizeBytes >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f GB", sizeBytes / (1024.0 * 1024.0 * 1024.0))
                else -> String.format(java.util.Locale.US, "%.0f MB", sizeBytes / (1024.0 * 1024.0))
            }

        val parameterLabel: String
            get() = if (parameterCount > 0L) {
                String.format(java.util.Locale.US, "%.2fB parameters", parameterCount / 1_000_000_000.0)
            } else {
                "Parameter count unknown"
            }
    }

    data class InferenceResult(
        val text: String,
        val modelId: String,
        val modelName: String,
        val backend: String
    )

    fun activeModelId(context: Context): String? =
        preferences(context).getString(KEY_ACTIVE_MODEL, null)

    fun currentLoadedModelId(): String? = loadedModelId

    /**
     * Re-hash the full private model file and compare it with its content-addressed ID.
     * Header parsing is an additional format check, not a substitute for hashing.
     */
    suspend fun verifyModelIntegrity(context: Context, modelId: String): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val file = runCatching { modelFile(appContext, modelId) }.getOrNull()
            ?: return@withContext false
        if (!file.isFile || file.length() < 1024L) return@withContext false
        val digest = MessageDigest.getInstance("SHA-256")
        runCatching {
            FileInputStream(file).buffered(1024 * 1024).use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            actual == modelId && LlamaEngine.readMetadata(file.absolutePath) != null
        }.getOrDefault(false)
    }

    /**
     * List valid GGUF files in the private model directory. Metadata is read from each GGUF
     * header; model weights are not loaded while listing.
     */
    suspend fun listModels(context: Context): List<LocalGgufModelInfo> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val selectedId = activeModelId(appContext)
        modelDirectory(appContext).listFiles { file ->
            file.isFile && file.extension.equals("gguf", ignoreCase = true)
        }.orEmpty().mapNotNull { file ->
            runCatching {
                val metadata = LlamaEngine.readMetadata(file.absolutePath) ?: return@mapNotNull null
                val id = file.nameWithoutExtension
                LocalGgufModelInfo(
                    id = id,
                    displayName = metadata.name.takeIf { it.isNotBlank() }
                        ?: preferences(appContext).getString("name_$id", null)
                        ?: "Imported GGUF model",
                    architecture = metadata.architecture.ifBlank { "Unknown architecture" },
                    quantLabel = metadata.quantLabel.ifBlank { "Unknown quantization" },
                    parameterCount = metadata.paramCount,
                    contextLength = metadata.contextLength,
                    sizeBytes = file.length(),
                    importedAtMs = file.lastModified(),
                    isSelected = id == selectedId,
                    isLoaded = id == loadedModelId
                )
            }.getOrNull()
        }.sortedByDescending { it.importedAtMs }
    }

    /**
     * Copy a user-selected document into app-private storage while hashing it. The GGUF header
     * is validated before the model is registered. A partial copy is never exposed as a model.
     */
    suspend fun importModel(context: Context, uri: Uri): LocalGgufModelInfo = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val directory = modelDirectory(appContext)
        check(directory.mkdirs() || directory.isDirectory) { "Unable to create private model storage." }

        val displayName = queryDisplayName(appContext, uri)
        val temporary = File.createTempFile("ritav-", ".partial", directory)
        var finalFile: File? = null
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("The selected file provider could not open this document.")

            input.use { source ->
                FileOutputStream(temporary).use { target ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        require(totalBytes <= MAX_MODEL_BYTES) {
                            "GGUF file is larger than the supported 12 GB import limit."
                        }
                        if (directory.usableSpace < buffer.size + STORAGE_RESERVE_BYTES) {
                            throw IllegalStateException("Not enough free device storage. Keep at least 96 MB free and try again.")
                        }
                        digest.update(buffer, 0, count)
                        target.write(buffer, 0, count)
                    }
                    target.fd.sync()
                }
            }

            require(totalBytes >= 1024L) { "The selected file is empty or too small to be a GGUF model." }
            val modelId = digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            val destinationFile = File(directory, "$modelId.gguf")
            finalFile = destinationFile
            if (destinationFile.exists()) {
                temporary.delete()
            } else {
                check(temporary.renameTo(destinationFile)) { "Could not move the imported model into private storage." }
            }

            val metadata = LlamaEngine.readMetadata(destinationFile.absolutePath)
                ?: throw IllegalArgumentException("This file is not a readable GGUF model. Choose a valid .gguf file.")
            preferences(appContext).edit()
                .putString("name_$modelId", displayName)
                .apply()

            val active = activeModelId(appContext)
            if (active.isNullOrBlank()) {
                preferences(appContext).edit().putString(KEY_ACTIVE_MODEL, modelId).apply()
            }

            LocalGgufModelInfo(
                id = modelId,
                displayName = metadata.name.takeIf { it.isNotBlank() } ?: displayName,
                architecture = metadata.architecture.ifBlank { "Unknown architecture" },
                quantLabel = metadata.quantLabel.ifBlank { "Unknown quantization" },
                parameterCount = metadata.paramCount,
                contextLength = metadata.contextLength,
                sizeBytes = destinationFile.length(),
                importedAtMs = destinationFile.lastModified(),
                isSelected = active.isNullOrBlank() || active == modelId,
                isLoaded = modelId == loadedModelId
            )
        } catch (error: Throwable) {
            temporary.delete()
            finalFile?.takeIf { candidate ->
                candidate.exists() && candidate.nameWithoutExtension != activeModelId(appContext)
            }?.let { candidate ->
                // A just-imported invalid file must not remain in the model list.
                runCatching { LlamaEngine.readMetadata(candidate.absolutePath) }.getOrNull()
                    ?: candidate.delete()
            }
            throw error
        }
    }

    /** Select a model without allocating its weights; it loads lazily on first agent request. */
    suspend fun setActiveModel(context: Context, modelId: String) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        engineMutex.withLock {
            val file = modelFile(appContext, modelId)
            require(file.isFile) { "The selected GGUF model no longer exists." }
            require(LlamaEngine.readMetadata(file.absolutePath) != null) { "The selected file is not a valid GGUF model." }
            if (loadedModelId != modelId) releaseEngineLocked()
            preferences(appContext).edit().putString(KEY_ACTIVE_MODEL, modelId).apply()
        }
    }

    /**
     * Load the selected GGUF using llama.cpp on the device CPU. Context is capped at 4096 tokens
     * for a conservative mobile memory footprint. A device-memory guard rejects clearly unsafe
     * model sizes before native allocation.
     */
    suspend fun loadModel(context: Context, modelId: String): LocalGgufModelInfo = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        engineMutex.withLock {
            loadModelLocked(appContext, modelId)
            listModels(appContext).firstOrNull { it.id == modelId }
                ?: throw IllegalStateException("Model was loaded but its metadata could not be read.")
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        engineMutex.withLock { releaseEngineLocked() }
    }

    suspend fun removeModel(context: Context, modelId: String) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        engineMutex.withLock {
            if (loadedModelId == modelId) releaseEngineLocked()
            modelFile(appContext, modelId).delete()
            val editor = preferences(appContext).edit().remove("name_$modelId")
            if (activeModelId(appContext) == modelId) editor.remove(KEY_ACTIVE_MODEL)
            editor.apply()
        }
    }

    /**
     * Run one complete chat turn. If a model is selected but not loaded, it is loaded on demand.
     * Calls are serialized because a LlamaEngine instance owns one native context/KV cache.
     */
    suspend fun generate(
        context: Context,
        systemPrompt: String,
        recentHistory: List<Pair<String, String>>,
        userMessage: String
    ): InferenceResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        engineMutex.withLock {
            val modelId = activeModelId(appContext)
                ?: throw IllegalStateException("No on-device GGUF model has been selected. Import a GGUF model in Settings → AI Models → On-device GGUF.")
            val activeEngine = if (loadedModelId == modelId && engine != null) {
                engine!!
            } else {
                loadModelLocked(appContext, modelId)
                engine ?: throw IllegalStateException("The local inference engine did not initialize.")
            }
            val model = modelInfo(appContext, modelId)
            val messages = buildLocalChatMessages(systemPrompt, recentHistory, userMessage)
            val output = StringBuilder()
            activeEngine.chat(
                messages = messages,
                params = SamplingParams(
                    nPredict = 512,
                    temperature = 0.65f,
                    topK = 40,
                    topP = 0.9f,
                    minP = 0.05f,
                    repeatPenalty = 1.08f,
                    repeatLastN = 64
                ),
                enableThinking = false
            ).collect { token ->
                if (output.length < MAX_GENERATED_CHARS) {
                    output.append(token.take(MAX_GENERATED_CHARS - output.length))
                }
            }

            val response = output.toString().trim()
            check(response.isNotBlank()) { "The GGUF model returned an empty response. Check its chat template and model compatibility." }
            InferenceResult(
                text = response,
                modelId = modelId,
                modelName = model.displayName,
                backend = runCatching { activeEngine.activeBackend() }.getOrDefault("CPU")
            )
        }
    }

    private fun loadModelLocked(context: Context, modelId: String) {
        if (loadedModelId == modelId && engine != null) return
        val file = modelFile(context, modelId)
        require(file.isFile && file.length() > 0L) { "The selected GGUF file is missing. Import it again." }
        val metadata = LlamaEngine.readMetadata(file.absolutePath)
            ?: throw IllegalArgumentException("The selected file is not a valid GGUF model.")

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memory = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memory)
        if (memory.totalMem > 0L) {
            val totalMemoryLimit = (memory.totalMem * 0.70).toLong().coerceAtLeast(512L * 1024L * 1024L)
            val availableMemoryLimit = (memory.availMem * 1.20).toLong()
            require(file.length() <= totalMemoryLimit && file.length() <= availableMemoryLimit) {
                "This model is too large for the memory currently available on this device. Close other apps or import a smaller quantized GGUF model."
            }
        }

        releaseEngineLocked()
        val candidate = LlamaEngine()
        try {
            val contextLength = metadata.contextLength.coerceIn(512L, 4096L).toInt()
            candidate.load(
                path = file.absolutePath,
                nGpuLayers = 0,
                nCtx = contextLength,
                nThreads = 0
            )
            engine = candidate
            loadedModelId = modelId
        } catch (error: Throwable) {
            runCatching { candidate.free() }
            engine = null
            loadedModelId = null
            val nativeReason = runCatching { LlamaEngine.lastLoadError() }.getOrNull().orEmpty()
            throw IllegalStateException(
                nativeReason.ifBlank { error.message ?: "Native GGUF model loading failed." },
                error
            )
        }
    }

    private fun releaseEngineLocked() {
        val current = engine
        engine = null
        loadedModelId = null
        if (current != null) runCatching { current.free() }
    }

    private fun modelInfo(context: Context, modelId: String): LocalGgufModelInfo {
        val file = modelFile(context, modelId)
        val metadata = LlamaEngine.readMetadata(file.absolutePath)
            ?: throw IllegalArgumentException("The selected GGUF model metadata is unreadable.")
        return LocalGgufModelInfo(
            id = modelId,
            displayName = metadata.name.takeIf { it.isNotBlank() }
                ?: preferences(context).getString("name_$modelId", null)
                ?: "Imported GGUF model",
            architecture = metadata.architecture.ifBlank { "Unknown architecture" },
            quantLabel = metadata.quantLabel.ifBlank { "Unknown quantization" },
            parameterCount = metadata.paramCount,
            contextLength = metadata.contextLength,
            sizeBytes = file.length(),
            importedAtMs = file.lastModified(),
            isSelected = activeModelId(context) == modelId,
            isLoaded = loadedModelId == modelId
        )
    }

    private fun modelDirectory(context: Context): File =
        File(context.noBackupFilesDir, MODEL_DIRECTORY)

    private fun modelFile(context: Context, modelId: String): File {
        require(modelId.matches(Regex("[a-f0-9]{64}"))) { "Invalid local model identifier." }
        return File(modelDirectory(context), "$modelId.gguf")
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun queryDisplayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromProvider.orEmpty()
            .ifBlank { uri.lastPathSegment.orEmpty() }
            .replace(Regex("[\\r\\n\\t]"), " ")
            .take(120)
            .ifBlank { "Imported GGUF model" }
    }

    internal fun buildLocalChatMessages(
        systemPrompt: String,
        recentHistory: List<Pair<String, String>>,
        userMessage: String
    ): List<ChatMessage> = buildList {
        add(ChatMessage("system", systemPrompt.take(MAX_SYSTEM_PROMPT_CHARS)))
        recentHistory.takeLast(MAX_HISTORY_MESSAGES).forEach { (role, text) ->
            val safeRole = if (role.equals("assistant", ignoreCase = true)) "assistant" else "user"
            if (text.isNotBlank()) add(ChatMessage(safeRole, text.take(MAX_HISTORY_MESSAGE_CHARS)))
        }
        add(ChatMessage("user", userMessage.take(MAX_USER_MESSAGE_CHARS)))
    }
}
