package com.engtap.app

import android.app.Application
import com.engtap.app.core.ai.AiTeacherEngine
import com.engtap.app.core.ai.GeminiNanoAiEngine
import com.engtap.app.core.translation.GoogleTranslateClient
import com.engtap.app.core.translation.HybridTranslator
import com.engtap.app.core.translation.MlKitTranslator
import com.engtap.app.core.tts.TtsManager
import com.engtap.app.core.update.AppUpdateManager
import com.engtap.app.data.local.EngTapDatabase
import com.engtap.app.data.preferences.SettingsRepository
import com.engtap.app.data.repository.VocabRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class EngTapApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: EngTapDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var vocabRepository: VocabRepository
        private set
    lateinit var mlKitTranslator: MlKitTranslator
        private set
    lateinit var googleTranslateClient: GoogleTranslateClient
        private set
    lateinit var hybridTranslator: HybridTranslator
        private set
    lateinit var ttsManager: TtsManager
        private set
    lateinit var aiTeacherEngine: AiTeacherEngine
        private set
    lateinit var appUpdateManager: AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = EngTapDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        vocabRepository = VocabRepository(database)
        mlKitTranslator = MlKitTranslator()
        googleTranslateClient = GoogleTranslateClient()
        aiTeacherEngine = GeminiNanoAiEngine()
        hybridTranslator = HybridTranslator(
            settingsRepository = settingsRepository,
            mlKitTranslator = mlKitTranslator,
            googleTranslateClient = googleTranslateClient,
            aiTeacherEngine = aiTeacherEngine
        )
        ttsManager = TtsManager(this)
        appUpdateManager = AppUpdateManager(this)

        applicationScope.launch {
            vocabRepository.ensureSeeded()
        }
    }
}
