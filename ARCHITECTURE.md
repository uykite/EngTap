# EngTap — Архитектура и дорожная карта

Нативное Android-приложение (Kotlin + Jetpack Compose + Material 3) для изучения английского по реальному контенту из **X (Twitter)**, Telegram, картинок и мемов. Работает на Android 11+ (`minSdk = 30`, `targetSdk = 35`).

## Этапы развития

### Этап 1 — Рабочий MVP (текущая сборка)
- **Системный оверлей поверх любого приложения (`EngTapAccessibilityService`)**:
  - Плавающая кнопка у края экрана (перетаскивается, прилипает к краю, запоминает позицию, скрывается из настроек приложения).
  - По тапу: `AccessibilityService.takeScreenshot()` → мгновенная копия `HardwareBuffer` в программный `Bitmap` → офлайн-распознавание **ML Kit Text Recognition** (bundled Latin).
  - **Тап по слову**: выбор слова с допуском касания + автоматический захват окружающего предложения из твита как контекста.
  - **Рамка пальцем (drag)**: выделение фразы или целого предложения в порядке чтения.
  - **Компактная карточка перевода** (Material 3 Dark, программная вёрстка без AppCompat): перевод, тип записи, TTS-озвучка (US), контекст, быстрый выбор категории, кнопки «+ В словарь» / автосохранение / «Ещё слово» / «Закрыть».
- **Быстрый гибридный переводчик (`HybridTranslator`)**:
  - По умолчанию: полностью офлайн **ML Kit Translation (EN → RU)** (~30 МБ пакет).
  - Опционально: **DeepL API** (свой ключ в настройках, автоопределение Free `:fx` vs Pro) с автоматическим фолбэком на ML Kit при ошибке или отсутствии сети.
- **Локальная база данных (Room / SQLite)**:
  - **16 предзаполненных категорий** для Twitter/X + возможность добавлять и удалять свои категории.
  - Защита от дублей по нормализованному тексту, поиск по слову/переводу/контексту, фильтры по категории и типу записи (`WORD`, `PHRASE`, `IDIOM`, `SLANG`, `SENTENCE`).
  - Редактирование записи, ручное добавление с переводом прямо в диалоге, удаление, TTS.
- **Material You Dark UI (4 вкладки)**:
  - `Тренировка` — живая статистика, чеклист первого запуска (оверлей + загрузка модели ML Kit), быстрый превью-тренажёр флеш-карточек, дорожная карта 6 режимов.
  - `Словарь` — поиск, чипы категорий с счётчиками, фильтр типа, карточки, bottom sheet редактирования.
  - `ИИ-Учитель` — контракт `AiTeacherEngine` и экран готовности Этапа 2 с числом слов в очереди на разбор.
  - `Настройки` — статус Accessibility Service, пауза плавающей кнопки, автосохранение, выбор переводчика + тест DeepL, управление категориями.

### Этап 2 — Локальный ИИ-учитель (Gemini Nano via Android AICore)
- Подключение `com.google.mlkit:genai-prompt` к системному **Android AICore** (on-device Gemini Nano на поддерживаемых устройствах).
- Перевод по-прежнему выполняется быстрым обычным переводчиком (`ML Kit` / `DeepL`), а Gemini Nano подключается для задач учителя:
  1. Авто-классификация по 16+ категориям и определение типа (`слово / идиома / сленг / фраза`).
  2. Контекстное объяснение оттенков значения, сленга и грамматики («почему здесь сказано именно так»).
  3. Генерация новых примеров и упражнений с пропусками на основе сохранённых слов.
  4. Разбор ошибок во время тренировок.
  5. Интерактивный чат с ИИ-учителем (практика диалога с обязательным использованием выученных слов).

### Этап 3 — Тренажёр в стиле Duolingo + SRS/FSRS
- Умный микс: очередь интервального повторения (FSRS поля уже заложены в `VocabEntryEntity`) + тематические уроки по категориям.
- 6 типов упражнений:
  1. Выбор перевода из 4 вариантов.
  2. Сборка предложения из плиток слов.
  3. Вставка пропущенного слова в контекст (оригинальный твит или пример от Gemini Nano).
  4. Сопоставление пар (слово ↔ перевод).
  5. Аудирование / диктант (TTS).
  6. Ручной ввод слова с клавиатуры.
- Мягкая геймификация: стрик дней, XP, уровни владения словами — **без ограничений по «жизням/сердечкам»**.

### Этап 4 — Резервное копирование
- Автоматический бэкап локальной базы Room + настроек в **Google Drive AppData** (без собственного бэкенда).
- Ручной экспорт и импорт в JSON / CSV (совместимый с Anki `.tsv`).

## Структура проекта

```text
app/src/main/java/com/engtap/app/
├── EngTapApplication.kt       # Инициализация БД, сидинга категорий, репозиториев, TTS
├── MainActivity.kt            # Edge-to-edge Activity + NavHost (4 вкладки)
├── data/
│   ├── local/                 # Room DB, Entity, DAO, 16 DefaultCategories
│   ├── preferences/           # DataStore SettingsRepository
│   └── repository/            # VocabRepository
├── core/
│   ├── text/                  # Нормализация и определение типа записи
│   ├── ocr/                   # Чистые модели, OcrSelectionEngine, MlKitOcrRecognizer
│   ├── translation/           # TranslatorEngine, MlKitTranslator, DeepLTranslator, HybridTranslator
│   ├── tts/                   # TtsManager (Locale.US)
│   └── ai/                    # Контракт AiTeacherEngine + Stage1StubAiEngine
├── overlay/
│   ├── OverlayStateHolder.kt
│   ├── OverlaySelectionCanvasView.kt
│   ├── OverlayTranslationCardBuilder.kt
│   └── EngTapAccessibilityService.kt
└── ui/
    ├── theme/                 # Material 3 Dark/Light + Pixel palette
    ├── practice/              # Экран тренировки и онбординга
    ├── dictionary/            # Словарь, поиск, фильтры, bottom sheet, ручное добавление
    ├── teacher/               # Экран ИИ-учителя (Этап 2)
    └── settings/              # Настройки оверлея, переводчика, категорий, бэкапа
```

## Схема Room (`engtap.db`)

- **`categories`**: `id`, `name` (unique), `iconEmoji`, `colorHex`, `isDefault`, `sortOrder`.
- **`vocab_entries`**: `id`, `originalText`, `normalizedText` (index), `translation`, `contextSentence`, `entryType`, `categoryId` (FK → `categories.id`), `aiExplanation`, `aiExamplesJson`, `aiEnriched`, `sourceApp`, `createdAt`, `updatedAt`, `masteryLevel`, `srsStability`, `srsDifficulty`, `nextReviewAt`, `reviewCount`, `lapseCount`.
- **`user_stats`**: `id = 1`, `currentStreak`, `longestStreak`, `totalXp`, `dailyGoalWords`, `lastPracticeDate`.
