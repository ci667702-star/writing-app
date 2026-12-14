package com.writingstudio.core.markdown

/** Markdown 본문에서 앱 내부 이미지 경로(images/파일명)를 찾는다. */
object ImageReferences {
    const val DIRECTORY = "images"

    private val pattern = Regex("""images/[A-Za-z0-9][A-Za-z0-9._-]*""")

    fun extract(markdown: String): Set<String> =
        pattern.findAll(markdown).map { it.value }.toSet()

    /** 앱 내부 이미지 상대 경로로 쓸 수 있는 안전한 값인지 (경로 조작 방지) */
    fun isSafeRelativePath(path: String): Boolean =
        pattern.matches(path) && !path.contains("..")

    fun markdownFor(relativePath: String, alt: String = "이미지"): String = "![$alt]($relativePath)"
}
