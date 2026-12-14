package com.writingstudio.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PdfPageSize(val label: String, val widthMm: Float, val heightMm: Float) {
    A5("A5", 148f, 210f),
    B6("B6", 128f, 182f),
    SHINGUK("신국판", 152f, 225f),
    A4("A4", 210f, 297f),
}

@Serializable
data class PdfOptions(
    val pageSize: PdfPageSize = PdfPageSize.A5,
    val font: FontChoice = FontChoice.SERIF,
    val fontSizePt: Float = 10.5f,
    val lineSpacing: Float = 1.6f,
    val marginMm: Float = 18f,
    val chapterStartsNewPage: Boolean = true,
    val includeCover: Boolean = true,
    val includeToc: Boolean = true,
    val includeAuthorNote: Boolean = true,
    val indentParagraphs: Boolean = false,
)
