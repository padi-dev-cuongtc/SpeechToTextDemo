package com.example.speechtotextdemo

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.util.Log.VERBOSE
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.antonkarpenko.ffmpegkit.FFmpegKit
import com.example.speechtotextdemo.data.fpt.FptAsrResponse
import com.example.speechtotextdemo.data.viettel.ViettelAsrResponse
import com.example.speechtotextdemo.databinding.ActivityTranscriptBinding
import com.google.gson.Gson
import com.ihsanbal.logging.Level
import com.ihsanbal.logging.LoggingInterceptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit


class TranscriptActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTranscriptBinding

    private val TOKEN_VIETTEL: String = "072f3b8d2977b183b341ea78eb2a464a"
    private val VIETTEL_URL: String = "https://viettelai.vn/asr/recognize"

    private val FPT_URL: String = "https://api.fpt.ai/hmi/asr/general"
    private val API_KEY_FPT: String = "OWjxbFJ3MHgBcT9FhRZS0O1VHSFxQK61"

    private var audioUri: Uri? = null

    val scope = CoroutineScope(Dispatchers.IO)
    val gson = Gson()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityTranscriptBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        if (intent.hasExtra(TranscriptWrapper.EXTRA_OPTION)) {
            when (intent.extras?.getInt(TranscriptWrapper.EXTRA_OPTION)) {
                TranscriptWrapper.VIETTEL -> {
                    binding.tvOption.text = "Viettel"
                }

                TranscriptWrapper.FPT -> {
                    binding.tvOption.text = "FPT"
                }

                else -> {}
            }
        }

        setupAction()

    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun setupAction() {
        binding.btnImport.setOnClickListener {
            importAudio()
        }
        binding.btnTranscript.setOnClickListener {
            if (audioUri != null) {
                transcriptAudio(audioUri!!)
//                transcriptAudio2(audioUri!!)
            } else {
                Toast.makeText(this, "Please import audio first", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun transcriptAudio(uri: Uri) {
        scope.launch {
            showLoading(true)
            try {
                val tempFile = copyUriToCache(uri)
                val denoisedFile = denoiseAudio(tempFile)
                val client = createOkHttpClient()

                val option = intent.extras?.getInt(TranscriptWrapper.EXTRA_OPTION)
                val request = when (option) {
                    TranscriptWrapper.VIETTEL -> buildViettelRequest(denoisedFile)
                    TranscriptWrapper.FPT -> buildFptRequest(denoisedFile)
                    else -> null
                }

                if (request == null) return@launch

                val responseBody = client.newCall(request).execute().body?.string() ?: ""
                Timber.tag("ASR").d("Raw:\n$responseBody")

                when (option) {
                    TranscriptWrapper.VIETTEL -> handleViettelResponse(responseBody)
                    TranscriptWrapper.FPT -> handleFptResponse(responseBody)
                }

            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    Toast.makeText(
                        this@TranscriptActivity,
                        "Upload failed: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                showLoading(false)
            }
        }
    }

    var resultLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val data: Intent? = result.data
                if (data != null) {
                    audioUri = data.data
                    val fileName = audioUri?.let { getFileName(it) }
                    binding.tvAudio.text = fileName
                }
            }
        }

    private fun importAudio() {
        val audio = Intent()
        audio.type = "audio/*"
        audio.action = Intent.ACTION_OPEN_DOCUMENT
        resultLauncher.launch(Intent.createChooser(audio, "Select Audio"))
    }

    @SuppressLint("Range")
    private fun getFileName(uri: Uri): String {
        var name = "unknown"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME))
            }
        }
        return name
    }

    private fun copyUriToCache(uri: Uri): File {
        val fileName = getFileName(uri)
        val safeFileName = sanitizeFileName(fileName)
        val tempFile = File(cacheDir, safeFileName)
        contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return tempFile
    }

    private fun sanitizeFileName(original: String): String {
        return original
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .lowercase()
    }

    private fun createOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(
                LoggingInterceptor.Builder()
                    .setLevel(Level.BODY)
                    .log(VERBOSE)
                    .tag("API_LOG")
                    .build()
            )
            .connectTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private fun buildViettelRequest(file: File): Request {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                file.name,
                file.asRequestBody("application/octet-stream".toMediaTypeOrNull())
            )
            .addFormDataPart("token", TOKEN_VIETTEL)
            .build()

        return Request.Builder()
            .url(VIETTEL_URL)
            .post(body)
            .addHeader("accept", "*/*")
            .build()
    }

    private fun buildFptRequest(file: File): Request {
        return Request.Builder()
            .url(FPT_URL)
            .post(file.asRequestBody("application/octet-stream".toMediaTypeOrNull()))
            .addHeader("api_key", API_KEY_FPT)
            .build()
    }

    private fun handleViettelResponse(json: String) {
        val asrResponse = gson.fromJson(json, ViettelAsrResponse::class.java)
        val fullText = asrResponse.response.result.joinToString(" ") { it.transcript ?: "" }
        runOnUiThread {
            binding.tvResult.text = fullText.ifBlank { "Không nhận dạng được" }
        }
    }

    private fun handleFptResponse(json: String) {
        val fptResponse = gson.fromJson(json, FptAsrResponse::class.java)
        if (fptResponse.status == 0) {
            val text = fptResponse.hypotheses?.joinToString(" ") { it.utterance } ?: ""
            runOnUiThread { binding.tvResult.text = text.ifBlank { "Không nhận dạng được" } }
        } else {
            runOnUiThread {
                binding.tvResult.text = "Error: ${fptResponse.message ?: "Unknown"}"
            }
        }
    }

    private fun showLoading(show: Boolean) {
        runOnUiThread {
            binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
            binding.btnTranscript.isEnabled = !show
            binding.btnImport.isEnabled = !show
        }
    }

    private fun splitAudioIntoChunks(inputFile: File, chunkDurationSec: Int = 30): List<File> {
        val outputDir = File(cacheDir, "chunks").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val outputPattern = File(outputDir, "chunk_%03d.wav").absolutePath

        val cmd = "-i \"${inputFile.absolutePath}\" -f segment -segment_time $chunkDurationSec -c copy \"$outputPattern\""
        FFmpegKit.execute(cmd)

        return outputDir.listFiles()?.sortedBy { it.name } ?: emptyList()
    }

    private fun transcriptAudio2(uri: Uri) {
        scope.launch {
            showLoading(true)
            try {
                val tempFile = copyUriToCache(uri)

                // Chia file thành nhiều đoạn 30s
//                val chunks = splitAudioIntoChunks(tempFile, 30)
                val chunks = splitAudioIntoChunksAndDenoise(tempFile, 30)
                if (chunks.isEmpty()) {
                    runOnUiThread {
                        Toast.makeText(this@TranscriptActivity, "Không thể chia audio", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val client = createOkHttpClient()
                val option = intent.extras?.getInt(TranscriptWrapper.EXTRA_OPTION)

                val allResults = mutableListOf<String>()

                // Gửi từng đoạn
                for ((index, chunk) in chunks.withIndex()) {
                    runOnUiThread {
                        binding.tvResult.text = "Đang xử lý đoạn ${index + 1}/${chunks.size}..."
                    }

                    val request = when (option) {
                        TranscriptWrapper.VIETTEL -> buildViettelRequest(chunk)
                        TranscriptWrapper.FPT -> buildFptRequest(chunk)
                        else -> null
                    }
                    if (request == null) continue

                    val responseBody = client.newCall(request).execute().body?.string() ?: ""

                    when (option) {
                        TranscriptWrapper.VIETTEL -> {
                            val asrResponse = gson.fromJson(responseBody, ViettelAsrResponse::class.java)
                            allResults.add(asrResponse.response.result.joinToString(" ") { it.transcript ?: "" })
                        }
                        TranscriptWrapper.FPT -> {
                            val fptResponse = gson.fromJson(responseBody, FptAsrResponse::class.java)
                            if (fptResponse.status == 0) {
                                allResults.add(fptResponse.hypotheses?.joinToString(" ") { it.utterance } ?: "")
                            }
                        }
                    }
                }

                // Ghép kết quả
                runOnUiThread {
                    binding.tvResult.text = allResults.joinToString(" ").ifBlank { "Không nhận dạng được" }
                }

            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    Toast.makeText(this@TranscriptActivity, "Upload failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            } finally {
                showLoading(false)
            }
        }
    }

    private fun splitAudioIntoChunksAndDenoise(
        inputFile: File,
        chunkDurationSec: Int = 30
    ): List<File> {
        val outputDir = File(cacheDir, "chunks").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val outputPattern = File(outputDir, "chunk_%03d.wav").absolutePath

        // Lọc nhiễu + chia file
        // afftdn = FFT denoise (nhẹ, chạy nhanh trên Android)
        val cmd = "-i \"${inputFile.absolutePath}\" -af afftdn -f segment -segment_time $chunkDurationSec -c:a pcm_s16le \"$outputPattern\""

        val session = FFmpegKit.execute(cmd)
        if (session.returnCode.isValueSuccess) {
            Log.d("FFmpeg", "Tách & lọc nhiễu thành công")
        } else {
            Log.e("FFmpeg", "Lỗi FFmpeg: ${session.failStackTrace}")
        }

        return outputDir.listFiles()?.sortedBy { it.name } ?: emptyList()
    }

    private fun denoiseAudio(inputFile: File): File {
        val outputFile = File(cacheDir, "denoised.wav").apply {
            if (exists()) delete()
        }

        val cmd = "-i \"${inputFile.absolutePath}\" -af afftdn -c:a pcm_s16le \"${outputFile.absolutePath}\""

        val session = FFmpegKit.execute(cmd)
        if (!session.returnCode.isValueSuccess) {
            Log.e("FFmpeg", "Lỗi lọc nhiễu: ${session.failStackTrace}")
            return inputFile // fallback: trả lại file gốc nếu fail
        }

        return outputFile
    }

}