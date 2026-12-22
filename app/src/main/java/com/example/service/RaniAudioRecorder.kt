package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val REC_TAG = "RaniAudioRecorder"
private const val SAMPLE_RATE = 16000
private const val CHANNELS = 1
private const val BITS_PER_SAMPLE = 16

data class VoiceRecordingItem(
    val file: File,
    val displayName: String,
    val sizeKb: Long,
    val timestampMs: Long
) {
    val path: String get() = file.absolutePath
}

/**
 * Live-call-safe WAV recorder.
 * When [RaniLiveStreamManager] is actively streaming mic PCM, this recorder taps directly into
 * the existing AudioRecord stream via [appendPcmChunk] so the live call mic never pauses or conflicts.
 * When the live stream is idle, it opens its own lightweight AudioRecord until stopped.
 */
class RaniAudioRecorder(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()
    private val recordingsDir: File by lazy {
        File(context.filesDir, "recordings").apply { mkdirs() }
    }

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _savedRecordings = MutableStateFlow<List<VoiceRecordingItem>>(emptyList())
    val savedRecordings: StateFlow<List<VoiceRecordingItem>> = _savedRecordings.asStateFlow()

    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath: StateFlow<String?> = _playingPath.asStateFlow()

    private var activeFile: File? = null
    private var outputStream: BufferedOutputStream? = null
    private var bytesWritten: Long = 0L
    private var timerJob: Job? = null
    private var standaloneJob: Job? = null
    private var standaloneRecord: AudioRecord? = null
    private var mediaPlayer: MediaPlayer? = null

    init {
        refreshRecordings()
    }

    fun refreshRecordings() {
        val list = recordingsDir.listFiles { f -> f.isFile && f.extension.equals("wav", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                VoiceRecordingItem(
                    file = file,
                    displayName = file.nameWithoutExtension.replace('_', ' '),
                    sizeKb = (file.length() / 1024L).coerceAtLeast(1L),
                    timestampMs = file.lastModified()
                )
            }
            .orEmpty()
        _savedRecordings.value = list
    }

    /**
     * Starts recording to a new local WAV file.
     * @param useLiveStreamTap true when [RaniLiveStreamManager] is actively reading mic PCM.
     */
    fun startRecording(useLiveStreamTap: Boolean): File? {
        if (_isRecording.value) return activeFile
        return try {
            stopPlayback()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val target = File(recordingsDir, "Rani_$stamp.wav")
            val bos = BufferedOutputStream(FileOutputStream(target))
            // Write placeholder 44-byte WAV header; finalized in stopRecording()
            bos.write(ByteArray(44))

            synchronized(writeLock) {
                activeFile = target
                outputStream = bos
                bytesWritten = 0L
                _recordingSeconds.value = 0
                _isRecording.value = true
            }

            timerJob?.cancel()
            timerJob = scope.launch {
                while (isActive && _isRecording.value) {
                    delay(1000L)
                    if (_isRecording.value) {
                        _recordingSeconds.value += 1
                    }
                }
            }

            if (!useLiveStreamTap) {
                startStandaloneCapture()
            }
            target
        } catch (e: Exception) {
            Log.e(REC_TAG, "Failed to start recording", e)
            cleanupOnFailure()
            null
        }
    }

    /**
     * Called from [RaniLiveStreamManager]'s AudioRecord loop when live mic is active.
     */
    fun appendPcmChunk(pcm: ByteArray, length: Int) {
        if (!_isRecording.value || length <= 0) return
        synchronized(writeLock) {
            val stream = outputStream ?: return
            try {
                stream.write(pcm, 0, length)
                bytesWritten += length
            } catch (e: Exception) {
                Log.w(REC_TAG, "Failed writing PCM chunk", e)
            }
        }
    }

    /**
     * If the live stream stops while recording is active, gracefully fall back to standalone capture.
     */
    fun ensureCaptureRunning(liveStreamCapturing: Boolean) {
        if (!_isRecording.value) return
        if (!liveStreamCapturing && standaloneJob?.isActive != true) {
            startStandaloneCapture()
        } else if (liveStreamCapturing && standaloneJob?.isActive == true) {
            stopStandaloneCapture()
        }
    }

    fun stopRecording(): File? {
        if (!_isRecording.value) return null
        _isRecording.value = false
        timerJob?.cancel()
        timerJob = null
        stopStandaloneCapture()

        val finishedFile: File?
        val totalPcmBytes: Long
        synchronized(writeLock) {
            finishedFile = activeFile
            totalPcmBytes = bytesWritten
            try {
                outputStream?.flush()
                outputStream?.close()
            } catch (_: Exception) {
            }
            outputStream = null
            activeFile = null
            bytesWritten = 0L
        }

        if (finishedFile != null && finishedFile.exists()) {
            try {
                writeWavHeader(finishedFile, totalPcmBytes)
            } catch (e: Exception) {
                Log.e(REC_TAG, "Failed finalizing WAV header", e)
            }
            refreshRecordings()
        }
        return finishedFile
    }

    @SuppressLint("MissingPermission")
    private fun startStandaloneCapture() {
        stopStandaloneCapture()
        standaloneJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            } catch (e: Exception) {
                Log.e(REC_TAG, "Standalone AudioRecord init failed", e)
                return@launch
            }
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                try {
                    recorder.release()
                } catch (_: Exception) {
                }
                return@launch
            }
            standaloneRecord = recorder
            val buffer = ByteArray(2048)
            try {
                recorder.startRecording()
                while (isActive && _isRecording.value) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        appendPcmChunk(buffer, read)
                    } else {
                        delay(15L)
                    }
                }
            } catch (e: Exception) {
                Log.w(REC_TAG, "Standalone capture loop ended", e)
            } finally {
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Exception) {
                }
                try {
                    recorder.release()
                } catch (_: Exception) {
                }
                if (standaloneRecord === recorder) {
                    standaloneRecord = null
                }
            }
        }
    }

    private fun stopStandaloneCapture() {
        val job = standaloneJob
        standaloneJob = null
        job?.cancel()
        val rec = standaloneRecord
        standaloneRecord = null
        if (rec != null) {
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (_: Exception) {
            }
            try {
                rec.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun writeWavHeader(file: File, pcmDataLen: Long) {
        val totalDataLen = pcmDataLen + 36L
        val byteRate = (SAMPLE_RATE * CHANNELS * BITS_PER_SAMPLE / 8).toLong()
        val header = ByteArray(44)
        // RIFF chunk
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen.toInt())
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        // fmt sub-chunk
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16) // PCM subchunk size
        writeShortLE(header, 20, 1) // AudioFormat = PCM
        writeShortLE(header, 22, CHANNELS.toShort())
        writeIntLE(header, 24, SAMPLE_RATE)
        writeIntLE(header, 28, byteRate.toInt())
        writeShortLE(header, 32, (CHANNELS * BITS_PER_SAMPLE / 8).toShort())
        writeShortLE(header, 34, BITS_PER_SAMPLE.toShort())
        // data sub-chunk
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, pcmDataLen.toInt())

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value shr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Short) {
        buf[offset] = (value.toInt() and 0xFF).toByte()
        buf[offset + 1] = ((value.toInt() shr 8) and 0xFF).toByte()
    }

    fun togglePlayback(item: VoiceRecordingItem) {
        if (_playingPath.value == item.path) {
            stopPlayback()
            return
        }
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(item.path)
                setOnCompletionListener {
                    stopPlayback()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            _playingPath.value = item.path
        } catch (e: Exception) {
            Log.e(REC_TAG, "Playback failed for ${item.path}", e)
            stopPlayback()
        }
    }

    fun stopPlayback() {
        val mp = mediaPlayer
        mediaPlayer = null
        _playingPath.value = null
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
    }

    fun shareRecording(context: Context, item: VoiceRecordingItem): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                item.file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Recording").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e(REC_TAG, "Share recording failed", e)
            false
        }
    }

    fun deleteRecording(item: VoiceRecordingItem) {
        if (_playingPath.value == item.path) {
            stopPlayback()
        }
        try {
            item.file.delete()
        } catch (_: Exception) {
        }
        refreshRecordings()
    }

    private fun cleanupOnFailure() {
        _isRecording.value = false
        timerJob?.cancel()
        timerJob = null
        synchronized(writeLock) {
            try {
                outputStream?.close()
            } catch (_: Exception) {
            }
            outputStream = null
            activeFile?.delete()
            activeFile = null
            bytesWritten = 0L
        }
    }

    fun release() {
        if (_isRecording.value) {
            stopRecording()
        }
        stopPlayback()
    }
}
