package com.asa.alarm

import com.asa.alarm.challenge.generateChallenge
import com.asa.alarm.data.ChallengeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengesTest {

    @Test
    fun customPhraseUsedVerbatim() {
        val c = generateChallenge(
            listOf(ChallengeType.PHRASE), snoozeCount = 0,
            customPhrase = "hands off the snooze button"
        )
        assertEquals("hands off the snooze button", c.prompt)
        assertEquals("hands off the snooze button", c.answer)
    }

    @Test
    fun walkingScalesWithSnoozesAndMercyCap() {
        val first = generateChallenge(listOf(ChallengeType.WALKING), snoozeCount = 0, walkBaseMeters = 75)
        assertEquals(75, first.walkMeters)
        val second = generateChallenge(listOf(ChallengeType.WALKING), snoozeCount = 1, walkBaseMeters = 75)
        assertEquals(100, second.walkMeters)
        val capped = generateChallenge(
            listOf(ChallengeType.WALKING), snoozeCount = 9, walkBaseMeters = 75, mercyRule = true
        )
        assertEquals(125, capped.walkMeters)
        val uncapped = generateChallenge(
            listOf(ChallengeType.WALKING), snoozeCount = 5, walkBaseMeters = 75, mercyRule = false
        )
        assertEquals(200, uncapped.walkMeters)
    }

    @Test
    fun photoWithoutReferenceFallsBackToPhrase() {
        val noRef = generateChallenge(listOf(ChallengeType.PHOTO), snoozeCount = 0, hasPhotoRef = false)
        assertEquals(ChallengeType.PHRASE, noRef.type)
        val withRef = generateChallenge(listOf(ChallengeType.PHOTO), snoozeCount = 0, hasPhotoRef = true)
        assertEquals(ChallengeType.PHOTO, withRef.type)
    }

    @Test
    fun mathAnswerIsCorrect() {
        repeat(20) {
            val c = generateChallenge(listOf(ChallengeType.MATH), snoozeCount = 2)
            val nums = Regex("\\d+").findAll(c.prompt).map { it.value.toInt() }.toList()
            assertEquals(3, nums.size)
            assertEquals((nums[0] * nums[1] + nums[2]).toString(), c.answer)
        }
    }

    @Test
    fun japaneseQuestionsCountHonored() {
        val c = generateChallenge(listOf(ChallengeType.JAPANESE), snoozeCount = 0, japaneseQuestions = 3)
        assertEquals(3, c.jaQuestions.size)
        assertTrue(c.jaQuestions.all { it.kana.isNotBlank() && it.romaji.isNotBlank() })
    }
}
