# SideQuest Privacy Policy

**Effective date:** 27 December 2026 · [Русская версия ниже](#политика-конфиденциальности-sidequest)

SideQuest ("the app") is an Android game that turns walks into short AI-written adventures. This policy explains what data the app handles, why, and the choices you have. The app is published by the SideQuest developer ("we"). Contact: **Report a problem or an idea** in **Explorer profile › Settings** of the app. We can't reply to these messages; if you need an answer, write to the developer's email address on the app's Google Play page.

## Summary

- No account, no ads, no advertising ID, no analytics, and we never sell data.
- Your adventures, notes, photos, and progress are stored **only on your device**.
- To write stories, the text you enter is sent to Google's Gemini AI through Firebase. Photos are sent only when you tap **Analyze photo**.
- If you report an AI text, we receive that text and your comment, without your name or photos. If you write to the developer from the app, we receive your message, also without your name.
- Crash reports are optional and can be turned off at any time.

## Data stored on your device

Adventures, chapters, your discovery notes and story choices, photos you attach (saved as a resized copy without the original metadata; a picture made with **Take photo** is taken by your phone's camera app, and its full-size file is deleted once the copy is saved), the last picture you made to share (until you share another one or delete an adventure), XP, achievements, and app settings, including the last city and options you chose (with **Use my location**, the approximate position it found). This data is never included in Android cloud backups. If you set up a new phone and choose to copy your apps and data from this one, Android can copy it straight from phone to phone (Android 9 or newer); the copy does not pass through us. It is deleted when you clear the app's storage or uninstall the app, separately on each phone. We have no copy of it, except for AI text you choose to report to us. If you write to us from the app, we receive that message and nothing from your adventures.

## Data sent to service providers

| What | Sent to | When and why |
| --- | --- | --- |
| Text you type into city search, and the selected settlement's coordinates | Photon by komoot (photon.komoot.io), and Nominatim by the OpenStreetMap Foundation (nominatim.openstreetmap.org), both using OpenStreetMap data. One of them is asked first, depending on the language; the other only if the first finds nothing or is unavailable | When you tap **Find city** or generate an adventure, to find the settlement and suitable places nearby, such as parks, squares and sculptures. If you wrote interests, the map service is also asked for the kinds of places that match them and for up to two words for their names, such as "beach" or "dragon"; it can recognise your interests from that. The provider also receives your IP address. |
| The map numbers of up to 50 places among which the stops are chosen, the titles of the Wikipedia articles about the stops, and the names of their photos. Nothing about you, but the providers receive your IP address | Nominatim, and Wikipedia, Wikidata and Wikimedia Commons by the Wikimedia Foundation | When you generate an adventure or replace a stop, to look up what is known about the places: the author of a sculpture, the year, an article, a photo. A photo is downloaded once and kept on your phone; if Android has cleared it, it is downloaded again when the app shows it next time, for example in the journal or under **My places**. |
| Your approximate location (never precise, never in the background) | The same map services: Photon and Nominatim | Only when you tap **Use my location** and allow approximate location, to find your town and places near you. If no suitable places are mapped nearby, the adventure starts from this approximate position and it is sent to Google with the other places. |
| Selected city, nearby mapped places and what is known about them, the season and whether it is light there (worked out on your phone), your time, mood, companions, interests, app language | Google, via Firebase AI Logic (Gemini Developer API) | When you tap **Generate adventure**, to choose places that match your interests and to write the adventure. |
| Adventure text, your discovery notes, chosen story direction, and the season and light at the next stop | Google, via Firebase AI Logic | When the next chapter is updated from your discovery, and when the ending is written: after you complete the last chapter, or when you tap **Write the ending** on an adventure finished earlier. |
| Coordinates of the stop you want to replace; then the adventure text, your saved discovery notes and the new stop | Photon and Nominatim; then Google, via Firebase AI Logic | Only when you confirm **Can't get there?**, to find another place nearby and write its task. |
| A photo you took or chose | Google, via Firebase AI Logic (or processed on your device if a local model is available) | Only when you tap **Analyze photo**. |
| Coordinates of a chapter's place, or of all remaining stops | The maps app or website that opens; for the whole route it is Google Maps | Only when you tap **Open in maps app** (without a maps app on the phone, openstreetmap.org opens) or **Show the whole route**. |
| An adventure you share: a picture with its title, city, ending or your notes and, if you leave it on, one of your photos; or the same as text with your notes and place names | The app you pick | Only when you tap **Share adventure** and then **Send picture** or **Send as text**. The picture is shown to you first. |
| Chapter or ending you ask to hear | Your phone's text-to-speech engine; with Google's engine, Google only when no offline voice for the language is installed | Only when you tap **Read chapter aloud** or **Read the ending aloud**. |
| The AI text you report (a story, a chapter, an ending or a photo description, with its place names), the reason you pick, your optional comment, the app's language and version, and the time | Us, in a Google Firebase database (Cloud Firestore) | Only when you tap **Report AI text** and then **Send**, so that we can find and fix harmful or wrong AI text. |
| A message you write to us, what it is about (a problem, an idea or something else), the app's language and version, your phone's model and Android version, and the time | Us, in the same Cloud Firestore database | Only when you tap **Write to the developer** in **Explorer profile › Settings** and then **Send**, so that we can fix problems and improve the app. |
| Device integrity attestation | Google, via Firebase App Check and Play Integrity | With each AI request, report and message to us, to block abuse of the service. |
| Crash reports: stack trace, device model, Android version, app version, and a random installation identifier | Google, via Firebase Crashlytics | Only if **Send crash reports** is on. You can turn it off on the first screen or in **Explorer profile › Settings**. |
| Subscription status and purchase token | Google Play | When you view or buy Premium. Payment details are handled by Google Play; we never see them. |

Reading aloud passes the chapter or the ending, which the AI wrote, to your phone's text-to-speech engine. SideQuest prefers a voice installed on the phone, which works offline and keeps the text on the device. If no voice for the story's language is installed yet, the engine may use an online voice; Google's engine then sends the text to Google to turn it into speech. SideQuest itself sends the text nowhere else. The engine is provided under its own terms.

**Report AI text** doesn't add your name, a device identifier, your photo or your saved notes to the report. A chapter that was updated from your discovery, and the ending, can repeat details from your notes, so check the text before you send it. We read reports only to improve the safety and quality of AI text and delete them within 12 months.

**Report a problem or an idea** doesn't add your name, contact details, a device identifier or anything from your adventures, so we can't reply to these messages. Please leave out personal details. We read them only to improve the app and delete them within 12 months.

After your second finished adventure, SideQuest may ask Google Play to show its rating prompt, at most once every 120 days. Google Play decides whether to show it and handles any rating or review under its own terms; SideQuest does not learn whether or how you rated it.

Do not include personal information such as names, addresses, or phone numbers in interests or discovery notes, and do not photograph people. AI output can be inaccurate; the app does not verify locations or that a mission was completed.

Google processes data under the [Google Privacy Policy](https://policies.google.com/privacy), the [Firebase privacy information](https://firebase.google.com/support/privacy), and the [Gemini API terms](https://ai.google.dev/gemini-api/terms). Crashlytics keeps crash data for up to 90 days. Photon is described at [photon.komoot.io](https://photon.komoot.io); Nominatim follows the [OSMF privacy policy](https://osmfoundation.org/wiki/Privacy_Policy), and Wikipedia, Wikidata and Wikimedia Commons the [Wikimedia privacy policy](https://foundation.wikimedia.org/wiki/Policy:Privacy_policy).

## Legal bases (EEA/UK)

Performance of the service you request (city search, AI stories, photo analysis, subscriptions); legitimate interests in preventing abuse (App Check) and in fixing harmful AI text and problems in the app (reports and messages you send); consent for crash reports, which you can withdraw at any time.

## Your choices and rights

You can use the app without photos, turn off crash reports, delete a single adventure with its notes and photos from the journal, and remove all local data by clearing the app's storage or uninstalling the app. Depending on where you live, you may have rights to access, correct, delete, or object to processing of personal data, and to complain to a data protection authority. Because we hold no account or cloud copy of your data, most requests are fulfilled by the controls above. Reports of AI text and messages to us carry no name or account, so to have one deleted, tell us roughly when you sent it and what it was about. For anything else, use the contacts at the top of this page.

## Children

SideQuest is not directed to children under 13 and should be used by younger players only with a parent or guardian.

## Changes

We will update this page and its effective date when practices change. Material changes will be announced in the app's release notes.

---

# Политика конфиденциальности SideQuest

**Дата вступления в силу:** 27 декабря 2026 г.

SideQuest («приложение») — игра для Android, которая превращает прогулки в короткие приключения, написанные ИИ. Здесь описано, какие данные обрабатывает приложение, зачем и как ими управлять. Издатель — разработчик SideQuest («мы»). Связь: кнопка **«Сообщить о проблеме или идее»** в настройках профиля в приложении. Ответить на такое сообщение мы не можем; если нужен ответ, напиши на адрес разработчика, указанный на странице приложения в Google Play.

## Коротко

- Нет аккаунта, рекламы, рекламного идентификатора и аналитики; мы никогда не продаём данные.
- Приключения, заметки, фото и прогресс хранятся **только на твоём устройстве**.
- Чтобы написать историю, введённый текст отправляется в Google Gemini через Firebase. Фото отправляется, только если нажать **«Анализировать фото»**.
- Если пожаловаться на текст ИИ, мы получим этот текст и твой комментарий, без имени и фото. Если написать разработчику из приложения, мы получим сообщение — тоже без имени.
- Отчёты о сбоях необязательны и отключаются в любой момент.

## Данные на устройстве

Приключения, главы, заметки о находках и выбор направления истории, приложенные фото (уменьшенная копия без исходных метаданных; снимок по кнопке **«Сделать фото»** делает камера телефона, а его полноразмерный файл удаляется, как только копия сохранена), последняя картинка, приготовленная для отправки (пока не отправишь другую или не удалишь приключение), опыт, достижения и настройки, включая последний выбранный город и параметры (при **«Определить по геолокации»** — найденное примерное местоположение). Эти данные никогда не попадают в облачные резервные копии Android. Если при настройке нового телефона ты выберешь копирование приложений и данных с этого, Android может перенести их напрямую с телефона на телефон (Android 9 и новее); через нас эта копия не проходит. Данные удаляются при очистке хранилища приложения или его удалении — на каждом телефоне отдельно. У нас нет их копии, кроме текста ИИ, на который ты решишь пожаловаться. Если написать нам из приложения, мы получим это сообщение и ничего из твоих приключений.

## Данные, передаваемые поставщикам услуг

| Что | Кому | Когда и зачем |
| --- | --- | --- |
| Текст поиска города и координаты выбранного населённого пункта | Photon от komoot (photon.komoot.io) и Nominatim от OpenStreetMap Foundation (nominatim.openstreetmap.org), оба на данных OpenStreetMap. Какой сервис спрашивается первым, зависит от языка; второй — только если первый ничего не нашёл или недоступен | При нажатии **«Найти город»** или создании приключения — чтобы найти населённый пункт и подходящие места рядом: парки, площади, скульптуры и другие. Если указаны интересы, картографический сервис получает ещё виды подходящих мест и до двух слов для поиска по названию, например «пляж» или «дракон»; по ним можно понять, что тебе интересно. Поставщик также получает твой IP-адрес. |
| Номера на карте до 50 мест, из которых выбираются точки, названия статей о выбранных точках в Википедии и названия их фотографий. О тебе там ничего нет, но поставщики получают твой IP-адрес | Nominatim, а также Википедия, Wikidata и Wikimedia Commons от Wikimedia Foundation | При создании приключения или замене точки — чтобы узнать, что известно о местах: автор скульптуры, год, статья, фотография. Фотография скачивается один раз и хранится на телефоне; если Android её удалил, она скачается снова, когда приложение опять будет её показывать, например в журнале или в разделе **«Мои места»**. |
| Твоё примерное местоположение (никогда не точное и не в фоне) | Те же картографические сервисы: Photon и Nominatim | Только при нажатии **«Определить по геолокации»** и разрешении на примерное местоположение — чтобы найти твой город и места рядом. Если рядом нет подходящих мест на карте, приключение начинается из этой примерной точки, и она передаётся в Google вместе с другими местами. |
| Выбранный город, места рядом и что о них известно, время года и светло ли там сейчас (это вычисляет телефон), время на прогулку, настроение, компания, интересы, язык приложения | Google через Firebase AI Logic (Gemini Developer API) | При нажатии **«Создать приключение»** — чтобы подобрать места по твоим интересам и написать приключение. |
| Текст приключения, заметки о находках, выбранное направление, время года и светло ли у следующей точки | Google через Firebase AI Logic | При обновлении следующей главы по твоей находке и для развязки: после завершения последней главы или по кнопке **«Написать развязку»** в приключении, пройденном раньше. |
| Координаты точки, которую ты хочешь заменить; затем текст приключения, сохранённые заметки о находках и новая точка | Photon и Nominatim; затем Google через Firebase AI Logic | Только если подтвердить замену по кнопке **«Сюда не попасть?»** — чтобы найти рядом другое место и написать задание для новой точки. |
| Снятое или выбранное фото | Google через Firebase AI Logic (или обработка на устройстве, если доступна локальная модель) | Только при нажатии **«Анализировать фото»**. |
| Координаты места из главы или всех оставшихся точек | Приложение или сайт карт, который откроется; для всего маршрута это Google Карты | Только при нажатии **«Открыть в картах»** (если на телефоне нет карт, откроется openstreetmap.org) или **«Показать весь маршрут»**. |
| Приключение, которым ты делишься: картинка с названием, городом, развязкой или заметками и, если её оставить, одной из твоих фотографий; либо то же текстом, с заметками и названиями мест | Приложение, которое ты выберешь | Только при нажатии **«Поделиться приключением»**, а затем **«Отправить картинку»** или **«Отправить текстом»**. Сначала ты видишь саму картинку. |
| Глава или развязка, которую ты хочешь послушать | Синтезатор речи телефона; у синтезатора Google — Google, только если голос для языка не установлен на телефон | Только при нажатии **«Прочитать главу вслух»** или **«Прочитать развязку вслух»**. |
| Текст ИИ, на который ты жалуешься (история, глава, развязка или описание фото, с названиями мест), выбранная причина, комментарий по желанию, язык и версия приложения, время | Мы, в базе данных Google Firebase (Cloud Firestore) | Только если нажать **«Пожаловаться на текст ИИ»**, а затем **«Отправить»**, — чтобы находить и исправлять вредные или неверные тексты ИИ. |
| Твоё сообщение нам и его тема (проблема, идея или другое), язык и версия приложения, модель телефона и версия Android, время | Мы, в той же базе данных Cloud Firestore | Только если нажать **«Написать разработчику»** в разделе **Профиль исследователя › Настройки**, а затем **«Отправить»**, — чтобы исправлять ошибки и улучшать приложение. |
| Подтверждение целостности устройства | Google через Firebase App Check и Play Integrity | С каждым запросом к ИИ, каждой жалобой и сообщением нам — для защиты от злоупотреблений. |
| Отчёты о сбоях: трассировка, модель устройства, версия Android и приложения, случайный идентификатор установки | Google через Firebase Crashlytics | Только если включено **«Отправлять отчёты о сбоях»**. Отключить можно на первом экране или в **Профиль исследователя › Настройки**. |
| Статус подписки и токен покупки | Google Play | При просмотре или покупке Premium. Платёжные данные обрабатывает Google Play; мы их не видим. |

Чтение вслух передаёт текст главы или развязки, написанный ИИ, синтезатору речи твоего телефона. SideQuest выбирает голос, установленный на телефоне: он работает без интернета, и текст остаётся на устройстве. Если голос для языка истории ещё не установлен, синтезатор может использовать онлайн-голос — тогда синтезатор Google отправляет текст в Google, чтобы озвучить его. Сам SideQuest больше никуда этот текст не отправляет. Синтезатор работает по своим условиям.

**«Пожаловаться на текст ИИ»** не добавляет к жалобе имя, идентификатор устройства, фото и сохранённые заметки. Глава, обновлённая по твоей находке, и развязка могут повторять детали из заметок, поэтому проверь текст перед отправкой. Мы читаем жалобы только для того, чтобы тексты ИИ становились безопаснее и лучше, и удаляем их в течение 12 месяцев.

**«Сообщить о проблеме или идее»** не добавляет имя, контакты, идентификатор устройства и ничего из приключений, поэтому ответить на такое сообщение мы не можем. Не указывай в нём личные данные. Мы читаем сообщения только для того, чтобы улучшать приложение, и удаляем их в течение 12 месяцев.

После второго завершённого приключения SideQuest может попросить Google Play показать окно оценки — не чаще раза в 120 дней. Показывать ли его, решает Google Play, и оценку или отзыв обрабатывает он же по своим условиям; SideQuest не узнаёт, оценил ли ты приложение и как.

Не указывай в интересах и заметках личные данные (имена, адреса, телефоны) и не фотографируй людей. Ответы ИИ могут быть неточными; приложение не проверяет местоположение и выполнение миссий.

Google обрабатывает данные согласно [Политике конфиденциальности Google](https://policies.google.com/privacy), [информации о конфиденциальности Firebase](https://firebase.google.com/support/privacy) и [условиям Gemini API](https://ai.google.dev/gemini-api/terms). Crashlytics хранит данные о сбоях до 90 дней. Сервис Photon описан на [photon.komoot.io](https://photon.komoot.io); Nominatim работает по [политике конфиденциальности OSMF](https://osmfoundation.org/wiki/Privacy_Policy), Википедия, Wikidata и Wikimedia Commons — по [политике конфиденциальности Wikimedia](https://foundation.wikimedia.org/wiki/Policy:Privacy_policy).

## Правовые основания (ЕЭЗ/Великобритания)

Исполнение запрошенной услуги (поиск, истории ИИ, анализ фото, подписка); законный интерес в защите от злоупотреблений (App Check) и в исправлении вредных текстов ИИ и ошибок приложения (отправленные жалобы и сообщения); согласие на отчёты о сбоях, которое можно отозвать в любой момент.

## Твои права

Можно не использовать фото, отключить отчёты о сбоях, удалить отдельное приключение вместе с заметками и фото из журнала, а чтобы стереть все локальные данные — очистить хранилище приложения или удалить его. В зависимости от страны у тебя могут быть права на доступ, исправление, удаление данных, возражение против обработки и жалобу в надзорный орган. Поскольку у нас нет аккаунтов и облачных копий, большинство запросов выполняется описанными выше способами. В жалобах на текст ИИ и сообщениях нам нет имени и аккаунта, поэтому, чтобы удалить своё, напиши, когда примерно оно отправлено и о чём. По остальным вопросам пиши туда же: контакты указаны в начале этой страницы.

## Дети

SideQuest не предназначен для детей младше 13 лет; младшие игроки должны играть вместе с родителем или опекуном.

## Изменения

При изменении практики мы обновим эту страницу и дату вступления в силу и сообщим о существенных изменениях в примечаниях к выпуску.
