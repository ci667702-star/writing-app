package com.writingstudio.core.common

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

object Formatters {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val number = NumberFormat.getIntegerInstance(Locale.KOREA)
    private val fullDate = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREA)
    private val shortDate = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREA)
    private val time = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREA)
    private val dateTime = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm", Locale.KOREA)
    private val fileStamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.KOREA)

    fun count(value: Int): String = number.format(value)

    fun chars(value: Int): String = "${count(value)}자"

    fun date(millis: Long): String = fullDate.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun time(millis: Long): String = time.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun dateTime(millis: Long): String = dateTime.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun fileStamp(millis: Long): String = fileStamp.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** 오늘이면 시각, 올해면 "M월 d일", 그 외에는 전체 날짜 */
    fun relative(millis: Long): String {
        val dateTime = Instant.ofEpochMilli(millis).atZone(zone)
        val today = LocalDate.now(zone)
        return when {
            dateTime.toLocalDate() == today -> time.format(dateTime)
            dateTime.year == today.year -> shortDate.format(dateTime)
            else -> fullDate.format(dateTime)
        }
    }

    fun fileSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.KOREA, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.KOREA, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
