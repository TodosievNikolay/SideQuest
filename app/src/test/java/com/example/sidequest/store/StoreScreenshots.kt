package com.example.sidequest.store

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.core.ui.ThemeMode
import com.example.sidequest.data.billing.QuotaStatus
import com.example.sidequest.data.quest.DiscoveryDraft
import com.example.sidequest.data.quest.DiscoveryDraftStore
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.AdventureRewards
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.EpilogueParser
import com.example.sidequest.domain.adventure.ExplorerProfile
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.visitedPlaces
import com.example.sidequest.feature.generator.AdventureGenerationState
import com.example.sidequest.feature.generator.AdventurePreviewScreen
import com.example.sidequest.feature.generator.AdventureSetupScreen
import com.example.sidequest.feature.generator.CitySearchState
import com.example.sidequest.feature.home.HomeScreen
import com.example.sidequest.feature.journal.JournalScreen
import com.example.sidequest.feature.profile.ProfileScreen
import com.example.sidequest.feature.quest.EpilogueStatus
import com.example.sidequest.feature.quest.NarrationState
import com.example.sidequest.feature.quest.PhotoUiState
import com.example.sidequest.feature.quest.PlaceChangeState
import com.example.sidequest.feature.quest.QuestAdaptationState
import com.example.sidequest.feature.quest.QuestJournalState
import com.example.sidequest.feature.quest.QuestLoadState
import com.example.sidequest.feature.quest.QuestScreen
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Renders the app's real screens with sample adventures. As a test it checks that every main screen
 * draws in both languages; with -PstoreScreenshots=docs/store it also writes the Play listing images.
 */
@RunWith(RobolectricTestRunner::class)
abstract class StoreScreenshots(private val folder: String, private val sample: Sample) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    class Sample(
        val city: QuestCity,
        val adventure: Adventure,
        val discovery: String,
        val laterDiscoveries: List<String>,
        val epilogue: String,
        val finished: List<Pair<Adventure, List<String>>>,
    )

    private val now = System.currentTimeMillis()
    private val active = QuestProgress(
        adventure = sample.adventure,
        completedChapters = 1,
        discoveries = listOf(
            QuestDiscovery(0, sample.discovery, DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED),
        ),
        startedAtEpochMillis = now,
    )
    private val journal = listOf(active) + sample.finished.mapIndexed { index, (adventure, notes) ->
        val finishedAt = now - TimeUnit.DAYS.toMillis(7L * index + 1)
        QuestProgress(
            adventure = adventure,
            completedChapters = 3,
            discoveries = notes.mapIndexed { chapter, text ->
                QuestDiscovery(chapter, text, DiscoveryChoice.CONNECT, DiscoveryAdaptationState.APPLIED)
            },
            startedAtEpochMillis = finishedAt - TimeUnit.HOURS.toMillis(1),
            completedAtEpochMillis = finishedAt,
        )
    }
    private val ended = active.copy(
        completedChapters = 3,
        discoveries = (listOf(sample.discovery) + sample.laterDiscoveries).mapIndexed { chapter, text ->
            QuestDiscovery(chapter, text, DiscoveryChoice.EXAMINE.takeIf { chapter < 2 }, DiscoveryAdaptationState.APPLIED)
        },
        completedAtEpochMillis = now,
        epilogue = sample.epilogue,
    )
    private val profile = ExplorerProfile.fromQuests(journal)
    private val player = PlayerProgress.fromCompletedChapters(journal.sumOf { it.completedChapters }.toLong())

    @Test
    fun home() = capture("1-home") {
        HomeScreen({}, {}, QuestLoadState.Ready(active, player), {}, {}, {}, journal.visitedPlaces(), {}, it)
    }

    @Test
    fun setup() = capture("2-setup") {
        AdventureSetupScreen(
            state = AdventureGenerationState.Idle, onGenerate = {}, onCancelGeneration = {}, onBack = {},
            citySearchState = CitySearchState.Idle, selectedCity = sample.city,
            onSearchCity = {}, onSelectCity = {}, onCityQueryChanged = {}, onUseLocation = {}, onLocationDenied = {},
            quota = QuotaStatus(premium = false, remaining = 3, limit = 3, nextResetAtMillis = null, gift = true),
            onOpenPremium = {}, modifier = it,
        )
    }

    @Test
    fun firstChapter() = capture("3-chapter") { Quest(active.copy(completedChapters = 0, discoveries = emptyList()), it) }

    @Test
    fun changedChapter() {
        // A chapter that follows from the first note, with the second one written and ready to be completed.
        DiscoveryDraftStore(compose.activity)
            .save(active.adventure.id, 1, DiscoveryDraft(sample.laterDiscoveries.first(), DiscoveryChoice.CONNECT))
        capture("4-discovery", scrollTo = R.string.complete_mission) { Quest(active, it) }
    }

    @Test
    fun journal() = capture("5-journal") {
        JournalScreen(QuestJournalState.Ready(journal, profile), {}, {}, false, {}, {}, it)
    }

    @Test
    fun profile() = capture("6-profile") {
        ProfileScreen(
            journalState = QuestJournalState.Ready(journal, profile), photoState = PhotoUiState(),
            onRefreshAiStatus = {}, onDownloadModel = {}, onBack = {}, onRetryLoading = {},
            premium = false, crashReportsEnabled = true, onCrashReportsChange = {},
            themeMode = ThemeMode.SYSTEM, onThemeModeChange = {}, onOpenPremium = {}, modifier = it,
        )
    }

    @Test
    fun ending() = capture("7-ending") { Quest(ended, it) }

    @Test
    fun route() = capture("8-route") {
        AdventurePreviewScreen(
            adventure = sample.adventure, onBack = {}, onStartQuest = {}, startingQuest = false, startFailed = false,
            quota = QuotaStatus(premium = false, remaining = 2, limit = 3, nextResetAtMillis = null, gift = true), onGenerateAnother = {},
            regenerating = null, regenerationError = null, onCancelRegeneration = {}, onOpenPremium = {}, modifier = it,
        )
    }

    @Test
    @Config(qualifiers = "+w1024dp-h500dp-land-mdpi")
    fun featureGraphic() {
        compose.setContent { SideQuestTheme { FeatureGraphic() } }
        save("feature-graphic", 1024, 500)
    }

    @Test
    fun sampleStoriesFitTheLimitsOfRealOnes() {
        assertTrue(sample.epilogue.length <= EpilogueParser.MAX_LENGTH)
        (sample.finished.map { it.first } + sample.adventure).forEach { adventure ->
            assertTrue(adventure.introduction.length <= AdventureResponseParser.MAX_INTRODUCTION_LENGTH)
            adventure.chapters.forEach {
                assertTrue(it.title.length <= AdventureResponseParser.MAX_TITLE_LENGTH)
                assertTrue(it.storyContext.orEmpty().length <= AdventureResponseParser.MAX_STORY_CONTEXT_LENGTH)
                assertTrue(it.mission.length <= AdventureResponseParser.MAX_MISSION_LENGTH)
                assertTrue(it.completionCriteria.length <= AdventureResponseParser.MAX_COMPLETION_LENGTH)
            }
        }
    }

    @Composable
    private fun Quest(quest: QuestProgress, modifier: Modifier) = QuestScreen(
        questState = QuestLoadState.Ready(quest, player), saving = false, saveFailed = false,
        adaptationState = QuestAdaptationState.IDLE, placeChangeState = PlaceChangeState.IDLE,
        epilogueStatus = EpilogueStatus.IDLE, rewards = AdventureRewards.of(quest, journal),
        photoState = PhotoUiState(), narrationState = NarrationState(),
        onToggleNarration = { _, _ -> }, onStopNarration = {}, onCompleteMission = { _, _, _, _ -> },
        onAdaptStory = { _, _ -> }, onKeepOriginalChapter = { _, _ -> }, onChangePlace = { _, _ -> },
        onWriteEpilogue = {}, onPhotoSelected = { _, _, _ -> },
        onAnalyzePhoto = { _, _, _ -> }, onRemovePhoto = { _, _, _ -> }, onAbandonQuest = { _, _ -> },
        onRetryLoading = {}, onBack = {}, onOpenPlaces = {}, modifier = modifier,
    )

    private fun capture(name: String, @StringRes scrollTo: Int? = null, screen: @Composable (Modifier) -> Unit) {
        compose.setContent {
            SideQuestTheme {
                Surface(Modifier.fillMaxSize()) { screen(Modifier.padding(top = 12.dp)) }
            }
        }
        scrollTo?.let { compose.onNodeWithText(compose.activity.getString(it)).performScrollTo() }
        save(name, 1080, 1920)
    }

    private fun save(name: String, width: Int, height: Int) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        assertTrue("$name is ${bitmap.width}x${bitmap.height}", bitmap.width == width && bitmap.height == height)
        val target = System.getProperty("storeScreenshots") ?: return
        // Play wants listing images without transparency.
        bitmap.setHasAlpha(false)
        val file = File(target, "$folder/$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@Composable
private fun FeatureGraphic() {
    Box(Modifier.fillMaxSize()) {
        Image(
            painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Row(Modifier.fillMaxSize().padding(start = 72.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.app_name), color = MaterialTheme.colorScheme.primary,
                    fontSize = 84.sp, fontWeight = FontWeight.Black,
                )
                Text(
                    stringResource(R.string.onboarding_title), color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 36.sp, lineHeight = 42.sp,
                )
            }
            Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(520.dp))
            }
        }
    }
}

@Config(qualifiers = "en-rUS-w432dp-h768dp-night-400dpi")
class EnglishStoreScreenshots : StoreScreenshots("en-US", englishSample)

@Config(qualifiers = "ru-rRU-w432dp-h768dp-night-400dpi")
class RussianStoreScreenshots : StoreScreenshots("ru-RU", russianSample)

private val saxonGarden = place("Ogród Saski", "Park", 52.2412, 21.0079)
private val castleSquare = place("Plac Zamkowy", "Square", 52.2472, 21.0133)
private val krasinskiGarden = place("Ogród Krasińskich", "Park", 52.2489, 21.0010)

private fun place(name: String, category: String, latitude: Double, longitude: Double) =
    QuestPlace(name, name, category, latitude, longitude, "https://www.openstreetmap.org/")

private fun adventure(title: String, city: String, introduction: String, vararg chapters: AdventureChapter) = Adventure(
    id = title, title = title, introduction = introduction, estimatedDurationMinutes = 60, estimatedCostPln = 0,
    chapters = chapters.toList(), cityName = city,
)

private fun chapter(title: String, story: String, mission: String, done: String, place: QuestPlace) =
    AdventureChapter(title, mission, done, story, place)

private val englishSample = StoreScreenshots.Sample(
    city = QuestCity("warsaw", "Warsaw", "Masovian Voivodeship", "Poland", 52.2319, 21.0067, ""),
    adventure = adventure(
        "The Clockmaker's Missing Minute", "Warsaw, Poland",
        "A clockmaker has lost one minute of the city's time. Follow three traces through Warsaw and decide " +
            "where that minute has been hiding.",
        chapter(
            "The Quiet Bench", "The minute was last heard here, ticking under the leaves.",
            "Find a bench with a view you like. Sit for sixty seconds and list every sound you hear.",
            "You have at least three sounds written down.", saxonGarden.copy(fact = "This park opened to the public in 1727."),
        ),
        chapter(
            "The Bell That Hesitated", "The bell you heard rings a little late. Someone is stretching the minute here.",
            "Walk one slow loop around the column and count your steps. Pick the detail that looks oldest.",
            "You have a step count and one old detail.", castleSquare,
        ),
        chapter(
            "Sixty Seconds Returned", "Your sounds and steps add up to exactly one minute.",
            "Choose the spot where the minute should live and give it a name.",
            "The minute has a home and a name.", krasinskiGarden,
        ),
    ),
    discovery = "Leaves, a tram far away, and one bell that rang twice.",
    laterDiscoveries = listOf("Forty-two steps and a worn stone rose", "The minute lives inside the third lantern"),
    epilogue = "The bell rings twice, and this time you know why: it was calling the minute home. Forty-two steps past the " +
        "stone rose, the clockmaker opens his palm, and something small and golden slips into the third lantern. " +
        "All over Warsaw the clocks take a breath and agree. The lantern glows a little longer than the others now.",
    finished = listOf(
        adventure(
            "The Statue Who Wanted a Story", "Kraków, Poland", "A bored statue asks for a story by sunset.",
            chapter("A Bored Neighbour", "", "Find it.", "Found.", place("Planty", "Park", 50.06, 19.93)),
            chapter("Borrowed Words", "", "Ask it.", "Asked.", place("Rynek Główny", "Square", 50.06, 19.93)),
            chapter("The Last Line", "", "Tell it.", "Told.", place("Park Jordana", "Park", 50.06, 19.91)),
        ) to listOf("A stone lion with a chipped ear", "Pigeons walk in a spiral", "The statue likes comedies"),
        adventure(
            "Wind's Favourite Word", "Gdańsk, Poland", "The wind keeps repeating a single word.",
            chapter("First Letter", "", "Listen.", "Heard.", place("Park Oliwski", "Park", 54.41, 18.56)),
            chapter("Echo", "", "Repeat.", "Repeated.", place("Długi Targ", "Square", 54.34, 18.65)),
            chapter("The Word", "", "Say it.", "Said.", place("Park Reagana", "Park", 54.41, 18.62)),
        ) to listOf("It sounds like 'soon'", "Flags all point north", "The word was 'stay'"),
        adventure(
            "A Map Turned Upside Down", "Wrocław, Poland", "North has become south, and only you noticed.",
            chapter("New North", "", "Turn.", "Turned.", place("Park Szczytnicki", "Park", 51.11, 17.08)),
            chapter("Gnome's Advice", "", "Look down.", "Seen.", place("Rynek", "Square", 51.11, 17.03)),
            chapter("Right Way Up", "", "Draw it.", "Drawn.", place("Wzgórze Partyzantów", "Park", 51.10, 17.04)),
        ) to listOf("My shadow points at the river", "A tiny door by the pavement", "The map is happier this way"),
    ),
)

private val russianSample = StoreScreenshots.Sample(
    city = QuestCity("warsaw", "Варшава", "Мазовецкое воеводство", "Польша", 52.2319, 21.0067, ""),
    adventure = adventure(
        "Потерянная минута часовщика", "Варшава, Польша",
        "Часовщик потерял одну минуту городского времени. Пройди по трём следам через Варшаву и реши, " +
            "где эта минута пряталась.",
        chapter(
            "Тихая скамейка", "В последний раз минуту слышали здесь: она тикала под листьями.",
            "Найди скамейку с видом, который тебе нравится. Посиди шестьдесят секунд и запиши все звуки.",
            "Записано хотя бы три звука.", saxonGarden.copy(fact = "Парк открыли для публики в 1727 году."),
        ),
        chapter(
            "Колокол, который медлит", "Колокол из твоей заметки опаздывает. Кто-то растягивает минуту здесь.",
            "Медленно обойди колонну и посчитай шаги. Выбери деталь, которая кажется самой старой.",
            "Есть число шагов и одна старая деталь.", castleSquare,
        ),
        chapter(
            "Шестьдесят секунд дома", "Твои звуки и шаги складываются ровно в минуту.",
            "Выбери место, где минута будет жить, и дай ей имя.",
            "У минуты есть дом и имя.", krasinskiGarden,
        ),
    ),
    discovery = "Листья, далёкий трамвай и колокол, который прозвенел дважды.",
    laterDiscoveries = listOf("Сорок два шага и стёртая каменная роза", "Минута живёт в третьем фонаре"),
    epilogue = "Колокол звенит дважды, и теперь ясно почему: он звал минуту домой. В сорока двух шагах от каменной розы " +
        "часовщик разжимает ладонь, и что-то маленькое и золотое скользит в третий фонарь. Часы по всей Варшаве " +
        "переводят дух и наконец сходятся. А этот фонарь с тех пор горит чуть дольше остальных.",
    finished = listOf(
        adventure(
            "Статуя, которая хотела историю", "Краков, Польша", "Скучающая статуя просит историю до заката.",
            chapter("Скучный сосед", "", "Найди.", "Найдено.", place("Planty", "Park", 50.06, 19.93)),
            chapter("Чужие слова", "", "Спроси.", "Готово.", place("Rynek Główny", "Square", 50.06, 19.93)),
            chapter("Последняя строка", "", "Расскажи.", "Готово.", place("Park Jordana", "Park", 50.06, 19.91)),
        ) to listOf("Каменный лев со сколотым ухом", "Голуби ходят по спирали", "Статуя любит комедии"),
        adventure(
            "Любимое слово ветра", "Гданьск, Польша", "Ветер повторяет одно и то же слово.",
            chapter("Первая буква", "", "Слушай.", "Готово.", place("Park Oliwski", "Park", 54.41, 18.56)),
            chapter("Эхо", "", "Повтори.", "Готово.", place("Długi Targ", "Square", 54.34, 18.65)),
            chapter("Слово", "", "Скажи.", "Готово.", place("Park Reagana", "Park", 54.41, 18.62)),
        ) to listOf("Похоже на «скоро»", "Все флаги смотрят на север", "Это было слово «останься»"),
        adventure(
            "Карта вверх ногами", "Вроцлав, Польша", "Север стал югом, и заметил это только ты.",
            chapter("Новый север", "", "Повернись.", "Готово.", place("Park Szczytnicki", "Park", 51.11, 17.08)),
            chapter("Совет гнома", "", "Посмотри вниз.", "Готово.", place("Rynek", "Square", 51.11, 17.03)),
            chapter("Как надо", "", "Нарисуй.", "Готово.", place("Wzgórze Partyzantów", "Park", 51.10, 17.04)),
        ) to listOf("Моя тень показывает на реку", "Крошечная дверь у тротуара", "Карте так больше нравится"),
    ),
)
