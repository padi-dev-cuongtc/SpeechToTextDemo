package com.example.speechtotextdemo.data.fpt

data class FptAsrResponse(
    val status: Int,
    val hypotheses: List<Hypothesis>?,
    val message: String?,
    val id: String
)

data class Hypothesis(
    val utterance: String
)