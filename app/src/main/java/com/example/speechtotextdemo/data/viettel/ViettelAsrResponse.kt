package com.example.speechtotextdemo.data.viettel

data class ViettelAsrResponse(
    val code: Int,
    val message: String,
    val response: AsrResponseData
)

data class AsrResponseData(
    val result: List<AsrResult>
)

data class AsrResult(
    val transcript: String?,
    val word_alignment: List<WordAlignment>?,
    val utt: String?,
    val confidence: Double?,
    val segment: List<Double>?,
    val speaker_id: Int?,
    val speaker_name: String?,
    val speaker_undefined_id: Int?,
    val speaker_confidence: Int?
)

data class WordAlignment(
    val beg: Double,
    val confidence: Double,
    val end: Double,
    val word: String
)