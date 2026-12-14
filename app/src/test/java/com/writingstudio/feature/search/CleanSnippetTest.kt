package com.writingstudio.feature.search

import org.junit.Assert.assertEquals
import org.junit.Test

class CleanSnippetTest {
    @Test
    fun `마크다운 기호와 이미지를 걷어 내고 한 줄로 만든다`() {
        val raw = "---\n\n**굵은 글씨**와 *기울임*, ~~취소선~~이 섞인 문장.\n\n![삽화](images/a.png)\n\n# 제목\n> 인용\n- 항목"
        assertEquals("굵은 글씨와 기울임, 취소선이 섞인 문장. 제목 인용 항목", cleanSnippet(raw))
    }

    @Test
    fun `링크는 글자만 남긴다`() {
        assertEquals("여기 참고", cleanSnippet("[여기](https://example.com) 참고"))
    }
}
