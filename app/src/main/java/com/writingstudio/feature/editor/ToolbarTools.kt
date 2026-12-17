package com.writingstudio.feature.editor

import androidx.compose.ui.graphics.vector.ImageVector
import com.writingstudio.core.design.AppIcons

/**
 * 에디터 도구 막대에 놓을 수 있는 버튼.
 * id 는 설정(editorToolbarHidden)과 백업 파일에 그대로 저장되며 웹앱(web/src/lib/toolbar.ts)과 같다.
 */
data class ToolDef(val id: String, val label: String, val icon: ImageVector? = null, val open: String = "", val close: String? = null)

object ToolbarTools {
    val format: List<ToolDef> by lazy {
        listOf(
            ToolDef("heading", "제목", AppIcons.Title),
            ToolDef("bold", "굵게", AppIcons.FormatBold),
            ToolDef("italic", "기울임", AppIcons.FormatItalic),
            ToolDef("strike", "취소선", AppIcons.FormatStrikethrough),
            ToolDef("quote", "인용", AppIcons.FormatQuote),
            ToolDef("bullet", "목록", AppIcons.FormatListBulleted),
            ToolDef("numbered", "번호 목록", AppIcons.FormatListNumbered),
            ToolDef("code", "코드", AppIcons.Code),
            ToolDef("link", "링크", AppIcons.Link),
            ToolDef("image", "이미지", AppIcons.Image),
            ToolDef("rule", "구분선", AppIcons.HorizontalRule),
        )
    }

    /** 한 번에 넣는 기호. close 가 있으면 선택 영역을 감싼다. */
    val symbols: List<ToolDef> = listOf(
        symbol("“ ”", "“", "”"),
        symbol("‘ ’", "‘", "’"),
        symbol("…", "…"),
        symbol("—", "—"),
        symbol("·", "·"),
        symbol("「 」", "「", "」"),
        symbol("『 』", "『", "』"),
        symbol("#", "#"),
        symbol("*", "*"),
        symbol(">", ">"),
        symbol("-", "-"),
        symbol("!", "!"),
        symbol("~", "~"),
        symbol("[ ]", "[", "]"),
        symbol("( )", "(", ")"),
    )

    /** 도구 막대 오른쪽 끝에 늘 붙어 있는 이동 버튼 */
    val move: List<ToolDef> by lazy {
        listOf(
            ToolDef(TOP, "맨 위로", AppIcons.VerticalAlignTop),
            ToolDef(BOTTOM, "맨 아래로", AppIcons.VerticalAlignBottom),
        )
    }

    const val TOP = "top"
    const val BOTTOM = "bottom"

    val allIds: List<String> get() = (format + symbols + move).map { it.id }

    private fun symbol(label: String, open: String, close: String? = null) = ToolDef("sym:$open", label, open = open, close = close)
}
