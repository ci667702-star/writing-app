package com.writingstudio.core.datastore

import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.model.FontChoice
import com.writingstudio.domain.model.PdfPageSize
import com.writingstudio.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCodecTest {

    @Test
    fun `round trip keeps every value`() {
        val settings = AppSettings(
            themeMode = ThemeMode.DARK,
            editorFont = FontChoice.SERIF,
            editorFontSize = 21,
            autosaveEnabled = false,
            defaultAuthor = "작가",
            lastBackupAt = 123L,
            editorToolbarHidden = listOf("strike", "sym:…", "top"),
            pdfOptions = AppSettings().pdfOptions.copy(pageSize = PdfPageSize.B6, fontSizePt = 11f),
        )
        assertEquals(settings, SettingsRepositoryImpl.decode(SettingsRepositoryImpl.encode(settings)))
    }

    @Test
    fun `missing, broken or unknown data falls back to defaults`() {
        assertEquals(AppSettings(), SettingsRepositoryImpl.decode(null))
        assertEquals(AppSettings(), SettingsRepositoryImpl.decode("{not json"))
        // 미래 버전에서 추가된 키, 알 수 없는 enum 값은 무시
        val decoded = SettingsRepositoryImpl.decode("""{"themeMode":"NEON","editorFontSize":20,"futureKey":1}""")
        assertEquals(ThemeMode.SYSTEM, decoded.themeMode)
        assertEquals(20, decoded.editorFontSize)
    }
}
