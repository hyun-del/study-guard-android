package com.studyguard.app

/**
 * 최종 입력 단계에서 "진짜 공부 내용"인지 검증한다.
 * - 최소 10자 이상
 * - 자음/모음만 나열 금지
 * - 같은 글자 5회 이상 반복 금지
 * - 짧은 패턴 전체 반복 금지
 * - 너무 단순한 글자 구성 금지
 * - 두 단어 이상 (과목/단원/목표 등을 구체적으로)
 */
object StudyTextValidator {

    private val JAMO_ONLY = Regex("^[ㄱ-ㅎㅏ-ㅣ\\s.,!?~^_\\-]+$")
    private val SAME_CHAR_REPEAT = Regex("(.)\\1{4,}")
    private val REPEATED_PATTERN = Regex("^(.{1,4})\\1+$")

    fun validate(raw: String): String? {
        val text = raw.trim()
        if (text.length < 10) {
            return "최소 10자 이상 구체적으로 적어주세요! (예: 미적분Ⅰ 정적분 기출 10문제)"
        }
        if (JAMO_ONLY.matches(text)) {
            return "자음/모음만 나열하면 안 돼요. 실제 공부 내용을 적어주세요!"
        }
        if (SAME_CHAR_REPEAT.containsMatchIn(text)) {
            return "같은 글자 반복은 통과할 수 없어요. 정확히 적어주세요!"
        }
        if (REPEATED_PATTERN.matches(text)) {
            return "같은 내용을 반복하면 통과할 수 없어요. 정확히 적어주세요!"
        }
        val uniqueChars = text.filterNot { it.isWhitespace() }.toSet().size
        if (uniqueChars < 4) {
            return "내용이 너무 단순해요. 공부할 내용을 구체적으로 적어주세요!"
        }
        val tokens = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size < 2) {
            return "과목명이나 단원·목표를 포함해 두 단어 이상 정확히 적어주세요!"
        }
        return null
    }
}
