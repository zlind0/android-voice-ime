package com.litertime.android.storage

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelStorageTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun propertiesConfigReloadsWhenFileChanges() {
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        val sharedDir = tempFolder.newFolder("shared")

        val writer = ModelStorage(filesDir, cacheDir)
        val reader = ModelStorage(filesDir, cacheDir)

        assertEquals(StorageMode.APP, reader.getConfig().mode)
        assertTrue(writer.setSharedDirectory(sharedDir, StorageAccess.ALL_FILES, label = "models"))

        // Ensure mtime differs or reload reads updated properties cleanly
        val loaded = reader.getConfig()
        assertEquals(StorageMode.ANDROID, loaded.mode)
        assertEquals(sharedDir.absolutePath, loaded.path)
        assertEquals("models", loaded.label)
        assertEquals(File(sharedDir, "litert-cache"), reader.litertCacheDir())
    }

    @Test
    fun safTreeDocumentIdResolution() {
        assertEquals(
            "/storage/emulated/0/Download/models",
            ModelStorage.resolveTreeDocumentIdToPath("primary:Download/models"),
        )
        assertEquals(
            "/storage/emulated/0",
            ModelStorage.resolveTreeDocumentIdToPath("primary:"),
        )
        assertEquals(
            "/storage/ABCD-1234/AI/models",
            ModelStorage.resolveTreeDocumentIdToPath("ABCD-1234:AI/models"),
        )
    }

    @Test
    fun completenessIgnoresPartAndMigratingFiles() {
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        val storage = ModelStorage(filesDir, cacheDir)

        val gemma = ModelCatalog.findLlm("gemma4-e2b")!!
        val gemmaDir = storage.llmModelDir(gemma.id).apply { mkdirs() }
        File(gemmaDir, "${gemma.fileName}.part").writeBytes(byteArrayOf(1, 2, 3))
        File(gemmaDir, "${gemma.fileName}.migrating").writeBytes(byteArrayOf(1, 2, 3))
        assertFalse(storage.isLlmInstalled(gemma))

        File(gemmaDir, gemma.fileName).writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(storage.isLlmInstalled(gemma))
        assertFalse(storage.hasExactLlmSize(gemma))
    }

    @Test
    fun qwen3AsrUsesTheSelectedDownloadSource() {
        for (size in listOf("0.6B", "1.7B")) {
            val spec = requireNotNull(ModelCatalog.findAsr("qwen3-asr-${size.lowercase()}-int8"))
            val encoder = requireNotNull(spec.encoderFile)
            for (mirror in listOf(DownloadMirror.HUGGING_FACE, DownloadMirror.HF_MIRROR)) {
                assertEquals(
                    "${mirror.baseUrl}/${spec.repo}/resolve/${spec.revision}/$encoder?download=true",
                    spec.downloadUrl(encoder, mirror),
                )
            }
            val base = "https://modelscope.cn/models/zengshuishui/Qwen3-ASR-onnx/resolve/master"
            assertEquals("$base/model_$size/$encoder", spec.downloadUrl(encoder, DownloadMirror.MODELSCOPE))
            assertEquals(
                "$base/tokenizer/vocab.json",
                spec.downloadUrl("tokenizer/vocab.json", DownloadMirror.MODELSCOPE),
            )
        }
    }

    @Test
    fun qwen3AsrRequiresTheTokenizerAndCompleteModelFiles() {
        val storage = ModelStorage(tempFolder.newFolder("files"), tempFolder.newFolder("cache"))
        val spec = requireNotNull(ModelCatalog.findAsr("qwen3-asr-0.6b-int8"))
        val dir = storage.asrModelDir(spec.id)
        val vocab = File(dir, "tokenizer/vocab.json")
        spec.files.filter { it.fileName != "tokenizer/vocab.json" }.forEach { entry ->
            val file = File(dir, entry.fileName)
            file.parentFile?.mkdirs()
            java.io.RandomAccessFile(file, "rw").use { it.setLength(requireNotNull(entry.exactSizeBytes)) }
        }
        assertFalse(storage.isAsrInstalled(spec))

        vocab.writeBytes(byteArrayOf(123))
        assertFalse(storage.isAsrInstalled(spec))

        val vocabSpec = spec.files.first { it.fileName == "tokenizer/vocab.json" }
        java.io.RandomAccessFile(vocab, "rw").use { it.setLength(requireNotNull(vocabSpec.exactSizeBytes)) }
        assertTrue(storage.isAsrInstalled(spec))
    }

    @Test
    fun deleteAsrPreservesVadAndOtherModels() {
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        val storage = ModelStorage(filesDir, cacheDir)

        val vad = storage.vadFile().apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(9, 9, 9))
        }
        val whisper = ModelCatalog.findAsr("whisper-base")!!
        val whisperDir = storage.asrModelDir(whisper.id).apply { mkdirs() }
        whisper.files.forEach { f ->
            File(whisperDir, f.fileName).writeBytes(byteArrayOf(1, 2))
        }
        val extraDir = File(storage.asrModelsRoot(), "custom-other-app-model").apply { mkdirs() }
        val extraFile = File(extraDir, "weights.bin").apply { writeBytes(byteArrayOf(5)) }

        assertTrue(storage.isAsrInstalled(whisper))
        assertTrue(storage.deleteAsrModel(whisper.id))
        assertFalse(storage.isAsrInstalled(whisper))
        assertFalse(whisperDir.exists())
        assertTrue(vad.isFile)
        assertTrue(extraFile.isFile)
        assertFalse(storage.deleteAsrModel("vad"))
    }

    @Test
    fun gpuCrashMarkerAlwaysLivesInAppPrivateFilesDir() {
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        val sharedDir = tempFolder.newFolder("shared")
        val storage = ModelStorage(filesDir, cacheDir)
        assertTrue(storage.setSharedDirectory(sharedDir, StorageAccess.ALL_FILES))

        storage.writeGpuCrashMarker(12345, appVersionCode = 1)
        assertTrue(storage.hasGpuCrashMarker())
        assertTrue(storage.hasGpuCrashMarker(currentVersionCode = 1))
        assertTrue(storage.gpuCrashMarkerFile().absolutePath.startsWith(filesDir.absolutePath))
        assertFalse(File(sharedDir, "llm-models/gpu-crashed").exists())

        // Upgrading to version 2 automatically clears stale marker from version 1
        assertFalse(storage.hasGpuCrashMarker(currentVersionCode = 2))
        assertFalse(storage.gpuCrashMarkerFile().exists())

        storage.writeGpuCrashMarker(12346, appVersionCode = 2)
        assertTrue(storage.hasGpuCrashMarker(currentVersionCode = 2))

        storage.clearGpuCrashMarker()
        assertFalse(storage.hasGpuCrashMarker())
    }
}
