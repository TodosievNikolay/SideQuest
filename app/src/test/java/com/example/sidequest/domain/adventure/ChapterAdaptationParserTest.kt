package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class ChapterAdaptationParserTest {
    private val place = QuestPlace(
        "node:31529076", "Żarnowiec", QuestPlace.SETTLEMENT_AREA_CATEGORY,
        54.7887218, 18.0812105, "https://www.openstreetmap.org/node/31529076",
    )
    private val adventure = Adventure(
        id = "saved-quest",
        title = "Three Quiet Clues",
        introduction = "Use two discoveries to sketch a final symbol.",
        estimatedDurationMinutes = 30,
        estimatedCostPln = 0,
        chapters = (1..3).map { number ->
            AdventureChapter(
                title = "Clue $number",
                storyContext = "Clue $number contributes to the symbol.",
                mission = "Record visible detail $number.",
                completionCriteria = "Keep a note about detail $number.",
                place = place,
            )
        },
        cityName = "Żarnowiec, Pomeranian Voivodeship, Poland",
    )
    private val discovery = QuestDiscovery(
        chapterIndex = 0,
        text = "I found a turquoise crescent painted on a public sign.",
        choice = DiscoveryChoice.EXAMINE,
        adaptationState = DiscoveryAdaptationState.PENDING,
    )
    private val quest = QuestProgress(adventure, completedChapters = 1, discoveries = listOf(discovery))

    @Test
    fun parsesOnlyTheNextChapterTextAndRetainsItsAuthoritativePlace() {
        val parsed = ChapterAdaptationParser.parse(
            response(title = "  The Crescent's Echo  "),
            quest,
        )

        assertEquals("The Crescent's Echo", parsed.title)
        assertEquals("Your turquoise crescent points to a second shape.", parsed.storyContext)
        assertSame(place, parsed.place)
        assertEquals(1, quest.completedChapters)
        assertEquals("Clue 1", quest.adventure.chapters.first().title)
        assertEquals(30, quest.adventure.estimatedDurationMinutes)
        assertEquals(0, quest.adventure.estimatedCostPln)
    }

    @Test
    fun movesOnlyTheChapterBeingPlayedToTheNewPlace() {
        val square = QuestPlace("way:7", "Plac Zamkowy", "Square", 54.79, 18.08, "https://www.openstreetmap.org/way/7")
        val playing = quest.copy(discoveries = listOf(discovery.copy(adaptationState = DiscoveryAdaptationState.APPLIED)))

        val moved = ChapterAdaptationParser.parseMoved(response(), playing, square)

        assertSame(square, moved.place)
        assertEquals("Your turquoise crescent points to a second shape.", moved.storyContext)
        listOf(quest, playing.copy(completedChapters = 3), playing.copy(abandonedAtEpochMillis = 1)).forEach { notPlaying ->
            assertThrows(InvalidAdventureResponseException::class.java) {
                ChapterAdaptationParser.parseMoved(response(), notPlaying, square)
            }
        }
        assertThrows(InvalidAdventureResponseException::class.java) {
            ChapterAdaptationParser.parseMoved(response(title = "Clue 3"), playing, square)
        }
    }

    @Test
    fun ignoresModelSuppliedGeographyRewardsAndProgress() {
        val injected = response().dropLast(1) + """,
            "place":{"id":"invented","name":"Private Roof","latitude":0,"longitude":0},
            "completedChapters":3,"xp":999999,"estimatedCostPln":999999
        }"""

        val parsed = ChapterAdaptationParser.parse(injected, quest)

        assertSame(place, parsed.place)
        assertEquals(1, quest.completedChapters)
        assertEquals(discovery, quest.discoveries.single())
    }

    @Test
    fun rejectsMissingWrongTypedOrBlankFields() {
        val json = response()
        assertInvalid(json.replace("\"The Crescent's Echo\"", "17"))
        assertInvalid(json.replace("\"The Crescent's Echo\"", "null"))
        assertInvalid(response(title = " "))
        assertInvalid(response(storyContext = " "))
        assertInvalid(response(mission = " "))
        assertInvalid(response(completionCriteria = " "))
        assertInvalid("""{"title":"Only a title"}""")
    }

    @Test
    fun rejectsBrokenWordsInAdaptationsButKeepsOriginalMapNames() {
        assertInvalid(response(title = "The Cres\u0441ent"))
        assertInvalid(response(storyContext = "Broken-ق"))
        assertInvalid(response(mission = "Look at the sign\uFFFD"))
        assertInvalid(response(completionCriteria = "One s\u043Aetch."))

        val mapped = quest.copy(
            adventure = adventure.copy(
                cityName = "Tokyo東京",
                chapters = adventure.chapters.map { it.copy(place = place.copy(name = "ARTпарк")) },
            ),
        )
        val json = response(title = "ARTпарк in Tokyo東京")
        assertEquals("ARTпарк in Tokyo東京", ChapterAdaptationParser.parse(json, mapped).title)
    }

    @Test
    fun polishMapLabelsDoNotSwitchARussianStoryToEnglish() {
        val square = place.copy(name = "Skwer imienia Władysława Bartoszewskiego")
        val saved = adventure.copy(
            introduction = "Три следа.",
            chapters = listOf("знак", "цвет", "тень").map { clue ->
                AdventureChapter(
                    title = clue,
                    storyContext = "След ведёт к реке.",
                    mission = "У ${square.name} найди $clue.",
                    completionCriteria = "Запиши ответ.",
                    place = square,
                )
            },
        )
        val pending = quest.copy(adventure = saved)
        val update = response(
            title = "Бирюзовый след",
            storyContext = "Полумесяц указывает на воду.",
            mission = "У ${square.name} сравни цвет знака с отражением.",
            completionCriteria = "Назови два оттенка.",
        )
        assertEquals(StoryScript.Script.CYRILLIC, StoryScript.dominant(saved))
        assertSame(square, ChapterAdaptationParser.parse(update, pending).place)
        assertThrows(InvalidAdventureResponseException::class.java) {
            ChapterAdaptationParser.parse(response(), pending)
        }
    }

    @Test
    fun rejectsOverlongFields() {
        assertInvalid(response(title = "a".repeat(AdventureResponseParser.MAX_TITLE_LENGTH + 1)))
        assertInvalid(response(storyContext = "a".repeat(AdventureResponseParser.MAX_STORY_CONTEXT_LENGTH + 1)))
        assertInvalid(response(mission = "a".repeat(AdventureResponseParser.MAX_MISSION_LENGTH + 1)))
        assertInvalid(response(completionCriteria = "a".repeat(AdventureResponseParser.MAX_COMPLETION_LENGTH + 1)))
    }

    @Test
    fun rejectsTitlesAndMissionsDuplicatingCompletedOrFutureChapters() {
        assertInvalid(response(title = "clue 1"))
        assertInvalid(response(title = " Clue 3 "))
        assertInvalid(response(mission = "record visible detail 1."))
        assertInvalid(response(mission = "Record visible detail 3."))
    }

    @Test
    fun rejectsAnUnchangedChapterInsteadOfClaimingTheStoryWasUpdated() {
        val original = requireNotNull(quest.currentChapter)

        assertInvalid(response(
            title = original.title,
            storyContext = requireNotNull(original.storyContext),
            mission = original.mission,
            completionCriteria = original.completionCriteria,
        ))
    }

    @Test
    fun requiresExactlyOneValidPendingDiscoveryForAnIncompleteQuest() {
        listOf(
            quest.copy(completedChapters = 0),
            quest.copy(completedChapters = 3),
            quest.copy(discoveries = emptyList()),
            quest.copy(discoveries = listOf(discovery.copy(choice = null))),
            quest.copy(discoveries = listOf(discovery.copy(adaptationState = DiscoveryAdaptationState.APPLIED))),
            quest.copy(discoveries = listOf(discovery.copy(text = " "))),
            quest.copy(discoveries = listOf(discovery.copy(text = "x".repeat(QuestDiscovery.MAX_TEXT_LENGTH + 1)))),
            quest.copy(discoveries = listOf(discovery, discovery)),
            quest.copy(adventure = adventure.copy(chapters = adventure.chapters.take(2))),
        ).forEach { invalid ->
            assertThrows(InvalidAdventureResponseException::class.java) {
                ChapterAdaptationParser.validateRequest(invalid)
            }
        }
    }

    @Test
    fun adaptsFinalChapterWithEarlierDiscoveriesAndNoMappedPlaceForLegacyQuests() {
        val finalQuest = quest.copy(
            adventure = adventure.copy(chapters = adventure.chapters.map { it.copy(place = null) }),
            completedChapters = 2,
            discoveries = listOf(
                discovery.copy(adaptationState = DiscoveryAdaptationState.APPLIED),
                discovery.copy(chapterIndex = 1, text = "Three blue lines repeated the crescent's rhythm.", choice = DiscoveryChoice.CONNECT),
            ),
        )

        val parsed = ChapterAdaptationParser.parse(response(), finalQuest)

        assertEquals(null, parsed.place)
        assertEquals("The Crescent's Echo", parsed.title)
    }

    @Test
    fun acceptsANewDiscoveryWhenAnOlderSaveHasNoNoteForAnEarlierChapter() {
        val migratedQuest = quest.copy(
            completedChapters = 2,
            discoveries = listOf(discovery.copy(chapterIndex = 1)),
        )

        val parsed = ChapterAdaptationParser.parse(response(), migratedQuest)

        assertSame(place, parsed.place)
        assertEquals("The Crescent's Echo", parsed.title)
        assertEquals(1, migratedQuest.discoveries.size)
    }

    @Test
    fun rejectsMalformedJsonAndNonObjectResponses() {
        assertInvalid("{")
        assertInvalid("[]")
        assertInvalid("true")
    }

    private fun assertInvalid(json: String) {
        assertThrows(InvalidAdventureResponseException::class.java) {
            ChapterAdaptationParser.parse(json, quest)
        }
    }

    private fun response(
        title: String = "The Crescent's Echo",
        storyContext: String = "Your turquoise crescent points to a second shape.",
        mission: String = "Compare the noted crescent with one nearby public surface, then sketch the difference.",
        completionCriteria: String = "One comparison sketch and a short note.",
    ) = """{
        "title":"$title",
        "storyContext":"$storyContext",
        "mission":"$mission",
        "completionCriteria":"$completionCriteria"
    }"""
}
