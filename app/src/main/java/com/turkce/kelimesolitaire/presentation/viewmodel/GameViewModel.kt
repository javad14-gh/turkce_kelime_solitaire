package com.turkce.kelimesolitaire.presentation.viewmodel

import android.app.Activity
import android.content.Context
import com.turkce.kelimesolitaire.analytics.Analytics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.turkce.kelimesolitaire.ads.AdManager
import com.turkce.kelimesolitaire.data.model.FoundationSlot
import com.turkce.kelimesolitaire.data.model.LevelData
import com.turkce.kelimesolitaire.data.model.SolitaireCard
import com.turkce.kelimesolitaire.data.model.Word
import com.turkce.kelimesolitaire.data.model.WordDatabase
import com.turkce.kelimesolitaire.data.repository.WordRepository
import com.turkce.kelimesolitaire.domain.LevelGenerator
import com.turkce.kelimesolitaire.data.model.SavedGameSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.turkce.kelimesolitaire.presentation.util.LocaleHelper
import com.turkce.kelimesolitaire.data.dailyreward.DailyRewardManager
import com.turkce.kelimesolitaire.data.dailyreward.DailyRewardState
import com.turkce.kelimesolitaire.presentation.ui.components.InGameMessage
import com.turkce.kelimesolitaire.presentation.ui.components.MessageType
import com.turkce.kelimesolitaire.data.billing.InAppBillingManager
import com.turkce.kelimesolitaire.data.billing.MyketBillingConfig
import android.util.Log
import com.turkce.kelimesolitaire.presentation.util.GameSettingsManager
import com.turkce.kelimesolitaire.update.PlatformUpdater

sealed interface ScreenState {
    object Splash : ScreenState
    object InitialLoading : ScreenState
    object MainMenu : ScreenState
    object Loading : ScreenState
    object Gameplay : ScreenState
    object LevelComplete : ScreenState
    object Store : ScreenState // Full-screen store
}

enum class TutorialType {
    LEVEL_1_GUIDE,
    LEVEL_2_GUIDE,
    UNDO_UNLOCK,
    HINT_UNLOCK,
    JOKER_UNLOCK
}
enum class CoinPurpose(val cost: Int) {
    JOKER(200),
    UNDO(50),
    HINT(50),
    RESTART(15),
    EXTRA_MOVES(GameViewModel.EXTRA_MOVES_COIN_COST)
}

data class GameUiState(
    val showUpdateDialog: Boolean = false,
    val screenState: ScreenState = ScreenState.Splash,
    val previousScreenState: ScreenState = ScreenState.MainMenu,
    val levelNumber: Int = 1,
    val score: Int = 0,
    val coins: Int = 50,
    val levelData: LevelData? = null,
    val completedLevels: Set<Int> = emptySet(),
    val coinShortage: CoinPurpose? = null,
    // Solitaire board state
    val foundationSlots: List<FoundationSlot> = listOf(
        FoundationSlot(0), FoundationSlot(1), FoundationSlot(2), FoundationSlot(3)
    ),
    val tableauPiles: List<List<SolitaireCard>> = listOf(emptyList(), emptyList(), emptyList(), emptyList()),
    val stockPile: List<SolitaireCard> = emptyList(),
    val wastePile: List<SolitaireCard> = emptyList(),
    
    val totalWordsToMatch: Int = 0,
    val totalMatchedWordsCount: Int = 0,
    val movesRemaining: Int = 60,
    val selectedCardId: String? = null,
    val shakingCardId: String? = null,
    val levelCompletedBonus: Int = 50,
    val isLevelRewardDoubled: Boolean = false,
    val errorsInLevel: Int = 0,
    val hintedCardId: String? = null,
    val hintedTargetId: String? = null,
    val showOutofMovesDialog: Boolean = false,
    val completedCategoryName: String? = null,
    val shatteringJokerId: String? = null,
    val isAdFree: Boolean = false,
    val dailyRewardState: DailyRewardState? = null,
    val dailyRewardHasUnclaimed: Boolean = false,
    val restartCountInLevel: Int = 0,
    val showRestartDialog: Boolean = false,
    val isLevelWon: Boolean = false,

    // Booster progressive unlocks & free gifts
    val isUndoUnlocked: Boolean = false,
    val isHintUnlocked: Boolean = false,
    val isJokerUnlocked: Boolean = false,
    val freeUndoCount: Int = 0,
    val freeHintCount: Int = 0,
    val freeJokerCount: Int = 0,
    val isStarterPackPurchased: Boolean = false,
    val hasFreeUndo: Boolean = false,
    val hasFreeHint: Boolean = false,
    val hasFreeJoker: Boolean = false,
    val activeTutorial: TutorialType? = null,

    val shouldAnimateDeal: Boolean = true,
    val activeMessage: InGameMessage? = null
)


class GameViewModel : ViewModel() {
    companion object {
        const val EXTRA_MOVES_COIN_COST = 87
        const val EXTRA_MOVES_FOR_COINS = 7   // هر عددی که می‌خوای
        const val EXTRA_MOVES_FOR_AD = 7      // هر عددی که می‌خوای
    }
    private val undoStack = mutableListOf<SavedGameSession>()
    private var isAdvancingLevel = false
    private var levelsSinceLastAd = 0
    private val AD_INTERVAL_LEVELS = 3
    private var messageDismissJob: Job? = null

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()
    private var levelStartMs = 0L

    private fun logLevelEnd(result: String) {
        val s = _uiState.value
        Analytics.log("level_end", mapOf(
            "level" to s.levelNumber,
            "difficulty" to (s.levelData?.difficulty ?: ""),
            "result" to result,
            "moves_left" to s.movesRemaining,
            "errors" to s.errorsInLevel,
            "restarts" to s.restartCountInLevel,
            "duration_sec" to ((System.currentTimeMillis() - levelStartMs) / 1000)
        ))
    }
    private fun showCoinShortage(purpose: CoinPurpose) {
        Analytics.log("no_coins_popup", mapOf(
            "purpose" to purpose.name.lowercase(),
            "cost" to purpose.cost,
            "level" to _uiState.value.levelNumber
        ))
        _uiState.update { it.copy(coinShortage = purpose) }
    }

    fun dismissCoinShortage() {
        _uiState.update { it.copy(coinShortage = null) }
    }

    private val wordRepository = WordRepository()
    private val levelGenerator = LevelGenerator()
    private var wordDatabase: WordDatabase? = null
    private val adManager = AdManager.getInstance()

    fun showUserMessage(message: String, type: MessageType = MessageType.INFO) {
        val msg = InGameMessage(id = System.currentTimeMillis(), message = message, type = type)
        _uiState.update { it.copy(activeMessage = msg) }
        messageDismissJob?.cancel()
        messageDismissJob = viewModelScope.launch {
            delay(3200L)
            _uiState.update { current ->
                if (current.activeMessage?.id == msg.id) current.copy(activeMessage = null) else current
            }
        }
    }
    private fun resumeWithExtraMoves(context: Context, moves: Int) {
        _uiState.update {
            it.copy(
                movesRemaining = moves,
                showOutofMovesDialog = false,
                screenState = ScreenState.Gameplay,
                shouldAnimateDeal = false
            )
        }
        saveActiveSessionToPrefs(context)
    }
    fun dismissUserMessage() {
        messageDismissJob?.cancel()
        _uiState.update { it.copy(activeMessage = null) }
    }
    private fun logAd(source: String) =
        Analytics.log("ad_rewarded", mapOf("source" to source, "level" to _uiState.value.levelNumber))

    fun initDatabase(context: Context) {
        viewModelScope.launch {
            if (wordDatabase == null) {
                val db = wordRepository.loadDatabase(context)
                wordDatabase = db
                adManager.initialize(context) {
                    adManager.loadInterstitial(context)
                    adManager.loadRewarded(context)
                }
                _uiState.update { current ->
                    if (current.screenState == ScreenState.Loading) {
                        current.copy(screenState = ScreenState.MainMenu)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun onSplashFinished() {
        if (_uiState.value.screenState != ScreenState.Splash) return
        _uiState.update {
            it.copy(screenState = ScreenState.InitialLoading)
        }
        viewModelScope.launch {
            delay(1200L)   // کمی بیشتر از انیمیشن نوار (۱٫۰۵ ثانیه)
            _uiState.update { it.copy(screenState = ScreenState.MainMenu) }
        }
    }

    fun startNewGame(activity: Activity) {
        val db = wordDatabase ?: run {
            isAdvancingLevel = false
            return
        }
        val currentLvl = _uiState.value.levelNumber
        coveredJokerIds.clear()
        _uiState.update { it.copy(restartCountInLevel = 0, showRestartDialog = false) }
        
        undoStack.clear() // Clear undo history on fresh start
        clearActiveSessionFromPrefs(activity, currentLvl)
        
        val shouldShowAd = !_uiState.value.isAdFree &&
                           currentLvl > 5 && 
                           levelsSinceLastAd >= AD_INTERVAL_LEVELS

        if (shouldShowAd) {
            adManager.showInterstitial(activity) {
                levelsSinceLastAd = 0
                val prefs = activity.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
                prefs.edit().putInt("levels_since_last_ad", 0).apply()

                viewModelScope.launch {
                    loadLevelData(currentLvl, db, activity, minDisplayTimeMs = 600L)
                    saveActiveSessionToPrefs(activity)
                }
            }
        } else {
            viewModelScope.launch {
                loadLevelData(currentLvl, db, activity, minDisplayTimeMs = 800L)
                saveActiveSessionToPrefs(activity)
            }
        }
    }

    private suspend fun loadLevelData(
        levelNum: Int,
        db: WordDatabase,
        context: Context,
        minDisplayTimeMs: Long = 0L
    ) {
        val startTime = System.currentTimeMillis()
        val lastCategoryIds = if (levelNum != _uiState.value.levelNumber) {
            _uiState.value.levelData?.targetCategories?.map { it.id }?.toSet() ?: emptySet()
        } else {
            emptySet()
        }
        val isPersianLang = LocaleHelper.isPersian(context)
        val generated = withContext(Dispatchers.Default) {
            levelGenerator.generateLevel(db, levelNum, lastCategoryIds, isPersianLang)
        }
        val allWords = generated.targetWords

        val initialSlots = listOf(
            FoundationSlot(0),
            FoundationSlot(1),
            FoundationSlot(2),
            FoundationSlot(3)
        )

        val baseMoves = allWords.size + generated.targetCategories.size + generated.initialStock.size
        val bufferRatio = 0.20
        val bufferMoves = maxOf(2, (baseMoves * bufferRatio).toInt())
        val extraStockPass = when (generated.difficulty) {
            "Zor", "CokZor" -> generated.initialStock.size + 1   // یک دور کامل مخزن + یک recycle
            else -> 0
        }
        val calculatedMoves = when (levelNum) {
            1 -> 25
            2 -> 40
            else -> baseMoves + bufferMoves + extraStockPass
        }
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)

        val isUndoUnlocked = levelNum >= 4
        val isHintUnlocked = levelNum >= 8
        val isJokerUnlocked = levelNum >= 10

        var freeUndoCount = prefs.getInt("free_undo_count", if (prefs.getBoolean("has_free_undo", false)) 1 else 0)
        var freeHintCount = prefs.getInt("free_hint_count", if (prefs.getBoolean("has_free_hint", false)) 1 else 0)
        var freeJokerCount = prefs.getInt("free_joker_count", if (prefs.getBoolean("has_free_joker", false)) 1 else 0)
        val isStarterPackPurchased = prefs.getBoolean("is_starter_pack_purchased", false)

        var activeTutorial: TutorialType? = null

        // Check Level 1 interactive guide
        if (levelNum == 1 && !prefs.getBoolean("tutorial_lvl1_completed", false)) {
            activeTutorial = TutorialType.LEVEL_1_GUIDE
        }
        // Check Level 2 interactive guide
        if (levelNum == 2 && !prefs.getBoolean("tutorial_lvl2_completed", false)) {
            activeTutorial = TutorialType.LEVEL_2_GUIDE
        }

        // Check Undo tutorial (Level 2)
        if (levelNum >= 4 && !prefs.getBoolean("tutorial_undo_seen", false)) {
            activeTutorial = TutorialType.UNDO_UNLOCK
            freeUndoCount = maxOf(freeUndoCount, 1)
            prefs.edit()
                .putBoolean("tutorial_undo_seen", true)
                .putInt("free_undo_count", freeUndoCount)
                .putBoolean("has_free_undo", true)
                .apply()
        }

        // Check Hint tutorial (Level 8 - first Hard level)
        if (levelNum >= 8 && !prefs.getBoolean("tutorial_hint_seen", false)) {
            activeTutorial = TutorialType.HINT_UNLOCK
            freeHintCount = maxOf(freeHintCount, 1)
            prefs.edit()
                .putBoolean("tutorial_hint_seen", true)
                .putInt("free_hint_count", freeHintCount)
                .putBoolean("has_free_hint", true)
                .apply()
        }

        // Check Joker tutorial (Level 10 - first Very Hard level)
        if (levelNum >= 10 && !prefs.getBoolean("tutorial_joker_seen", false)) {
            activeTutorial = TutorialType.JOKER_UNLOCK
            freeJokerCount = maxOf(freeJokerCount, 1)
            prefs.edit()
                .putBoolean("tutorial_joker_seen", true)
                .putInt("free_joker_count", freeJokerCount)
                .putBoolean("has_free_joker", true)
                .apply()
        }

        if (minDisplayTimeMs > 0L) {
            val elapsed = System.currentTimeMillis() - startTime
            if (elapsed < minDisplayTimeMs) {
                delay(minDisplayTimeMs - elapsed)
            }
        }

        _uiState.update {
            it.copy(
                screenState = ScreenState.Gameplay,
                shouldAnimateDeal = true,
                levelNumber = levelNum,
                levelData = generated,
                foundationSlots = initialSlots,
                tableauPiles = generated.initialTableau,
                stockPile = generated.initialStock,
                wastePile = emptyList(),
                totalWordsToMatch = allWords.size,
                totalMatchedWordsCount = 0,
                movesRemaining = calculatedMoves,
                selectedCardId = null,
                shakingCardId = null,
                errorsInLevel = 0,
                isUndoUnlocked = isUndoUnlocked,
                isHintUnlocked = isHintUnlocked,
                isJokerUnlocked = isJokerUnlocked,
                freeUndoCount = freeUndoCount,
                freeHintCount = freeHintCount,
                freeJokerCount = freeJokerCount,
                hasFreeUndo = freeUndoCount > 0,
                hasFreeHint = freeHintCount > 0,
                hasFreeJoker = freeJokerCount > 0,
                isStarterPackPurchased = isStarterPackPurchased,
                activeTutorial = activeTutorial,
            )

        }
        levelStartMs = System.currentTimeMillis()
        Analytics.log("level_start", mapOf(
            "level" to levelNum,
            "difficulty" to generated.difficulty,
            "moves" to calculatedMoves,
            "restarts" to _uiState.value.restartCountInLevel,
            "resumed" to false,
            "fallback" to generated.isFallback
        ))
        isAdvancingLevel = false
    }

    fun dismissTutorial(context: Context) {
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        when (_uiState.value.activeTutorial) {
            TutorialType.LEVEL_1_GUIDE -> prefs.edit().putBoolean("tutorial_lvl1_completed", true).apply()
            TutorialType.LEVEL_2_GUIDE -> prefs.edit().putBoolean("tutorial_lvl2_completed", true).apply()
            else -> {}
        }
        _uiState.update { it.copy(activeTutorial = null) }
    }

    fun dismissCategoryCelebration() {
        _uiState.update { it.copy(completedCategoryName = null) }
    }

    fun selectCard(cardId: String?) {
        _uiState.update { it.copy(selectedCardId = cardId) }
    }

    fun drawFromStock(context: Context) {
        if (_uiState.value.movesRemaining <= 0 || _uiState.value.showOutofMovesDialog) {
            checkMovesRemaining()
            return
        }
        pushToUndoStack() // PUSH UNDO BEFORE DRAW
        val currentStock = _uiState.value.stockPile.toMutableList()
        val currentWaste = _uiState.value.wastePile.toMutableList()

        if (currentStock.isNotEmpty()) {
            val drawn = currentStock.removeAt(0).copy(isFaceUp = true)
            currentWaste.add(drawn)
            _uiState.update {
                it.copy(
                    stockPile = currentStock,
                    wastePile = currentWaste,
                    movesRemaining = maxOf(0, it.movesRemaining - 1),
                    selectedCardId = null
                )
            }
        } else {
            if (currentWaste.isNotEmpty()) {
                val recycled = currentWaste.map { it.copy(isFaceUp = false) }
                _uiState.update {
                    it.copy(
                        stockPile = recycled,
                        wastePile = emptyList(),
                        movesRemaining = maxOf(0, it.movesRemaining - 1),
                        selectedCardId = null
                    )
                }
            }
        }
        checkMovesRemaining()
        saveActiveSessionToPrefs(context)
    }

    fun attemptPlaceCards(cards: List<SolitaireCard>, targetSlot: FoundationSlot, context: Context): Boolean {
        if (cards.isEmpty()) return false
        if (_uiState.value.movesRemaining <= 0 || _uiState.value.showOutofMovesDialog) {
            checkMovesRemaining()
            return false
        }

        val updatedSlots = _uiState.value.foundationSlots.map { it.copy() }.toMutableList()
        val slotIdx = updatedSlots.indexOfFirst { it.id == targetSlot.id }
        if (slotIdx == -1) return false
        
        val activeSlot = updatedSlots[slotIdx]
        val currentLvl = _uiState.value.levelNumber
        val isReplay = _uiState.value.completedLevels.contains(currentLvl)

        var tempActiveCategory = activeSlot.activeCategory
        val tempMatchedWords = activeSlot.matchedWords.toMutableList()
        
        var successCount = 0
        var scoreDelta = 0
        var coinsDelta = 0
        var newlyMatchedWordsCount = 0

        // 1. Process category card first if present in the batch
        val categoryCardInBatch = cards.find { it.isCategory }
        if (categoryCardInBatch != null) {
            if (tempActiveCategory == null) {
                val resolvedCategory = categoryCardInBatch.category 
                    ?: _uiState.value.levelData?.targetCategories?.find { it.id == categoryCardInBatch.categoryId }
                if (resolvedCategory != null) {
                    tempActiveCategory = resolvedCategory
                    successCount++
                    scoreDelta += 10
                } else {
                    triggerShakeError(cards.firstOrNull()?.id)
                    return false
                }
            } else if (tempActiveCategory.id == categoryCardInBatch.categoryId) {
                // Category already active and matches
                successCount++
            } else {
                // Slot has a different category
                triggerShakeError(cards.firstOrNull()?.id)
                return false
            }
        }

        // 2. Process word cards
        val wordCards = cards.filter { !it.isCategory }
        for (card in wordCards) {
            if (tempActiveCategory == null) {
                break
            }

            val actualCategory = tempActiveCategory
            if (card.categoryId == actualCategory.id) {
                val wordToAdd = card.word ?: _uiState.value.levelData?.targetWords?.find { it.id == card.id.removePrefix("word_") }

                if (wordToAdd != null) {
                    if (!tempMatchedWords.any { it.id == wordToAdd.id }) {
                        tempMatchedWords.add(wordToAdd)
                        newlyMatchedWordsCount++
                    }
                    successCount++
                    scoreDelta += 10
                }
            } else {
                break
            }
        }

        if (successCount == cards.size) {
            val newSlot = activeSlot.copy(activeCategory = tempActiveCategory, matchedWords = tempMatchedWords)
            updatedSlots[slotIdx] = newSlot

            val (newTableaus, newWaste) = removeCardsFromSource(cards)
            val newTotalMatched = _uiState.value.totalMatchedWordsCount + newlyMatchedWordsCount


            pushToUndoStack()
            _uiState.update {
                it.copy(
                    foundationSlots = updatedSlots,
                    tableauPiles = newTableaus,
                    wastePile = newWaste,
                    score = it.score + scoreDelta,
                    coins = it.coins + coinsDelta,
                    totalMatchedWordsCount = newTotalMatched,
                    movesRemaining = maxOf(0, it.movesRemaining - 1),
                    selectedCardId = null,
                )
            }
            saveCoinsToPrefs(context, _uiState.value.coins)
            
            if (newTotalMatched < _uiState.value.totalWordsToMatch || _uiState.value.totalWordsToMatch == 0) {
                saveActiveSessionToPrefs(context)
            }
            checkExposedJokers()

            val targetCategory = tempActiveCategory
            if (targetCategory != null) {
                val totalForCategory = _uiState.value.levelData?.targetWords?.count { it.categoryId == targetCategory.id } ?: 4
                val requiredCount = if (totalForCategory > 0) totalForCategory else 4
                if (tempMatchedWords.isNotEmpty() && tempMatchedWords.size >= requiredCount) {
                    com.turkce.kelimesolitaire.presentation.util.GameSettingsManager.vibrateSuccess(context)
                    _uiState.update { it.copy(completedCategoryName = targetCategory.name) }
                    viewModelScope.launch {
                        delay(2200)
                        val currentSlots = _uiState.value.foundationSlots.toMutableList()
                        val sIdx = currentSlots.indexOfFirst { it.id == targetSlot.id }
                        if (sIdx != -1 && currentSlots[sIdx].activeCategory?.id == targetCategory.id) {
                            currentSlots[sIdx] = currentSlots[sIdx].copy(activeCategory = null, matchedWords = emptyList())
                            _uiState.update {
                                it.copy(foundationSlots = currentSlots, completedCategoryName = null)
                            }
                        }
                    }
                }
            }

            if (newTotalMatched >= _uiState.value.totalWordsToMatch && _uiState.value.totalWordsToMatch > 0) {
                _uiState.update { it.copy(isLevelWon = true) }
                viewModelScope.launch {
                    delay(1600L)
                    triggerLevelComplete(context)
                }
            } else {
                checkMovesRemaining()
            }
            return true
        } else {
            triggerShakeError(cards.firstOrNull()?.id)
            return false
        }
    }

    fun attemptStackCards(cards: List<SolitaireCard>, targetColIdx: Int, context: Context): Boolean {
        if (cards.isEmpty()) return false
        if (_uiState.value.movesRemaining <= 0 || _uiState.value.showOutofMovesDialog) {
            checkMovesRemaining()
            return false
        }
        if (_uiState.value.activeTutorial == TutorialType.LEVEL_1_GUIDE) {
            val isPersian = LocaleHelper.isPersian(context)
            showUserMessage(
                if (isPersian) "در آموزش فقط کارتی را که نشان داده شده حرکت بده 👆\u200F"
                else "Eğitimde sadece gösterilen kartı hareket ettir 👆",
                MessageType.INFO
            )
            return false
        }
        val tableaus = _uiState.value.tableauPiles.map { it.toMutableList() }
        if (targetColIdx !in 0..3) return false

        val movingTopCard = cards.first()

        // If cards are dropped back onto the exact same column they came from, it's a no-op
        val sourceColIdx = _uiState.value.tableauPiles.indexOfFirst { col -> col.any { it.id == movingTopCard.id } }
        if (sourceColIdx == targetColIdx) {
            return false
        }
        
        val targetCol = tableaus[targetColIdx]
        var isValidStack = false

        if (targetCol.isEmpty()) {
            isValidStack = true
        } else {
            val destinationBottomCard = targetCol.last()
            if (destinationBottomCard.isFaceUp) {
                // If destination card is a Category card, NO cards can be stacked on top of it!
                if (destinationBottomCard.isCategory) {
                    triggerShakeError(movingTopCard.id)
                    val isPersian = LocaleHelper.isPersian(context)
                    val msg = if (isPersian) {
                        "روی کارت دسته‌بندی نمی‌توان کارتی چید! کارت دسته را به اسلات‌های بالا منتقل کنید.\u200F"
                    } else {
                        "Kategori kartının üzerine kart konulamaz! Kategori kartını yukarı taşıyın."
                    }
                    showUserMessage(msg, MessageType.WARNING)
                    return false
                }

                if (movingTopCard.categoryId == destinationBottomCard.categoryId || 
                    movingTopCard.categoryId == "joker_wildcard" || 
                    destinationBottomCard.categoryId == "joker_wildcard") {
                    isValidStack = true
                }
            }
        }

        if (isValidStack) {
            pushToUndoStack()
            val (newTableaus, newWaste) = removeCardsFromSource(cards)
            val colList = newTableaus[targetColIdx].toMutableList()
            colList.addAll(cards.map { it.copy(isFaceUp = true) })
            
            val finalTableaus = newTableaus.mapIndexed { idx, col -> 
                if (idx == targetColIdx) colList else col 
            }

            _uiState.update {
                it.copy(
                    tableauPiles = finalTableaus,
                    wastePile = newWaste,
                    movesRemaining = maxOf(0, it.movesRemaining - 1),
                    selectedCardId = null
                )
            }
            checkMovesRemaining()
            saveActiveSessionToPrefs(context)
            checkExposedJokers()
            return true
        } else {
            triggerShakeError(movingTopCard.id)
            return false
        }
    }

    private val coveredJokerIds = mutableSetOf<String>()

    fun checkExposedJokers() {
        val currentState = _uiState.value
        if (currentState.shatteringJokerId != null) return

        // 1. Mark any Joker that has cards stacked on top of it as covered
        for (col in currentState.tableauPiles) {
            for (i in 0 until col.size - 1) {
                if (col[i].categoryId == "joker_wildcard") {
                    coveredJokerIds.add(col[i].id)
                }
            }
        }

        // 2. Find a Joker that WAS covered and is NOW exposed at the top of a column
        var exposedJokerId: String? = null
        for (col in currentState.tableauPiles) {
            if (col.isNotEmpty()) {
                val lastCard = col.last()
                if (lastCard.categoryId == "joker_wildcard" && coveredJokerIds.contains(lastCard.id)) {
                    exposedJokerId = lastCard.id
                    break
                }
            }
        }

        if (exposedJokerId != null) {
            coveredJokerIds.remove(exposedJokerId)
            triggerJokerShatter(exposedJokerId)
        }
    }

    private fun triggerJokerShatter(jokerId: String) {
        _uiState.update { it.copy(shatteringJokerId = jokerId) }
        viewModelScope.launch {
            delay(650)
            consumeAndRemoveJoker(jokerId)
        }
    }

    private fun consumeAndRemoveJoker(jokerId: String) {
        _uiState.update { state ->
            val newWaste = state.wastePile.filterNot { it.id == jokerId }
            val newTableaus = state.tableauPiles.map { col ->
                val filtered = col.filterNot { it.id == jokerId }.toMutableList()
                if (filtered.isNotEmpty()) {
                    val lastIdx = filtered.size - 1
                    filtered[lastIdx] = filtered[lastIdx].copy(isFaceUp = true)
                }
                filtered.toList()
            }
            state.copy(
                wastePile = newWaste,
                tableauPiles = newTableaus,
                shatteringJokerId = null
            )
        }
        checkExposedJokers()
    }

    private fun removeCardsFromSource(cards: List<SolitaireCard>): Pair<List<List<SolitaireCard>>, List<SolitaireCard>> {
        val cardIds = cards.map { it.id }.toSet()
        val newWaste = _uiState.value.wastePile.filterNot { it.id in cardIds }
        
        val newTableaus = _uiState.value.tableauPiles.map { col ->
            val updatedCol = col.filterNot { it.id in cardIds }.toMutableList()
            if (updatedCol.isNotEmpty()) {
                val lastIdx = updatedCol.size - 1
                updatedCol[lastIdx] = updatedCol[lastIdx].copy(isFaceUp = true)
            }
            updatedCol.toList()
        }

        return Pair(newTableaus, newWaste)
    }

    private fun triggerShakeError(cardId: String?) {
        if (cardId == null) return
        _uiState.update {
            it.copy(
                shakingCardId = cardId,
                errorsInLevel = it.errorsInLevel + 1
            )
        }
        viewModelScope.launch {
            delay(500)
            _uiState.update { it.copy(shakingCardId = null) }
        }
    }

    private fun checkMovesRemaining() {
        val s = _uiState.value
        if (s.movesRemaining <= 0 && s.totalMatchedWordsCount < s.totalWordsToMatch) {
            if (!s.showOutofMovesDialog) {
                Analytics.log("out_of_moves", mapOf(
                    "level" to s.levelNumber,
                    "matched" to s.totalMatchedWordsCount,
                    "total" to s.totalWordsToMatch
                ))
            }
            _uiState.update { it.copy(showOutofMovesDialog = true) }
        }
    }

    private fun triggerLevelComplete(context: Context) {
        logLevelEnd("win")
        val currentLvl = _uiState.value.levelNumber
        val isReplay = _uiState.value.completedLevels.contains(currentLvl)
        val bonus = if (isReplay) 10 else when (_uiState.value.levelData?.difficulty) {
            "Kolay" -> 15
            "Orta" -> 20
            "Zor" -> 25
            "CokZor" -> 35
            else -> 20
        }

        val updatedSet = _uiState.value.completedLevels + currentLvl

        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        if (currentLvl == 1) {
            prefs.edit().putBoolean("tutorial_lvl1_completed", true).apply()
        }
        if (currentLvl == 2) {
            prefs.edit().putBoolean("tutorial_lvl2_completed", true).apply()
        }
        if (currentLvl >= 5) {
            levelsSinceLastAd++
            prefs.edit().putInt("levels_since_last_ad", levelsSinceLastAd).apply()
        }

        _uiState.update {
            it.copy(
                screenState = ScreenState.LevelComplete,
                isLevelWon = false,
                levelCompletedBonus = bonus,
                isLevelRewardDoubled = false,
                coins = it.coins + bonus,
                completedLevels = updatedSet,
                activeTutorial = null
            )
        }

        saveCoinsToPrefs(context, _uiState.value.coins)
        saveCompletedLevelsToPrefs(context, updatedSet)
        clearActiveSessionFromPrefs(context, currentLvl)
    }

    fun purchaseExtraMoves(activity: Activity) {
        if (_uiState.value.coins >= EXTRA_MOVES_COIN_COST) {
            _uiState.update { it.copy(coins = it.coins - EXTRA_MOVES_COIN_COST) }
            saveCoinsToPrefs(activity, _uiState.value.coins)
            // purchaseExtraMoves
            Analytics.log("out_of_moves_choice", mapOf("choice" to "coins", "level" to _uiState.value.levelNumber))
            resumeWithExtraMoves(activity, EXTRA_MOVES_FOR_COINS)
        } else {
            showCoinShortage(CoinPurpose.EXTRA_MOVES)
        }
    }

    fun watchAdForExtraMoves(activity: Activity) {
        adManager.showRewarded(activity) {
            resumeWithExtraMoves(activity, EXTRA_MOVES_FOR_AD)
            Analytics.log("out_of_moves_choice", mapOf("choice" to "ad", "level" to _uiState.value.levelNumber))
            logAd("extra_moves")
        }
    }

    fun restartLevel(activity: Activity) {
        val db = wordDatabase ?: return
        logLevelEnd("restart")
        _uiState.update { it.copy(screenState = ScreenState.Loading) }
        viewModelScope.launch {
            loadLevelData(_uiState.value.levelNumber, db, activity, minDisplayTimeMs = 600L)
            saveActiveSessionToPrefs(activity)
        }
    }

    fun requestRestartLevel(activity: Activity) {
        // دیالوگ برای هر دو حالت (رایگان و پولی) باز می‌شود
        _uiState.update { it.copy(showRestartDialog = true) }
    }

    fun confirmFreeRestart(activity: Activity) {
        val isFirstFree = _uiState.value.restartCountInLevel == 0
        val type: String
        if (isFirstFree) {
            type = "free_first"                      // per-level free restart, does not touch the hourly timer
        } else {
            if (GameSettingsManager.getFreeRestartRemainingMs(activity) > 0) return   // guard
            GameSettingsManager.markFreeRestartUsed(activity)
            type = "free_hourly"
        }
        Analytics.log("restart", mapOf("type" to type, "level" to _uiState.value.levelNumber))
        _uiState.update {
            it.copy(showRestartDialog = false, restartCountInLevel = it.restartCountInLevel + 1)
        }
        restartLevel(activity)
    }

    fun confirmRestartWithCoins(activity: Activity, onShowToast: (String) -> Unit = {}) {
        val cost = 15
        if (_uiState.value.coins < cost) {
            showCoinShortage(CoinPurpose.RESTART) ; return
        }
        _uiState.update {
            it.copy(
                coins = it.coins - cost,
                showRestartDialog = false,
                restartCountInLevel = it.restartCountInLevel + 1
            )
        }
        Analytics.log("restart", mapOf("type" to "coins", "level" to _uiState.value.levelNumber))
        saveCoinsToPrefs(activity, _uiState.value.coins)
        restartLevel(activity)
    }

    fun confirmRestartWithAd(activity: Activity) {
        adManager.showRewarded(activity) { _ ->
            _uiState.update {
                it.copy(
                    showRestartDialog = false,
                    restartCountInLevel = it.restartCountInLevel + 1
                )
            }
            Analytics.log("restart", mapOf("type" to "ad", "level" to _uiState.value.levelNumber))
            logAd("restart")
            restartLevel(activity)
        }
    }

    fun dismissRestartDialog() {
        _uiState.update { it.copy(showRestartDialog = false) }
    }

    fun advanceToNextLevel(activity: Activity) {
        if (isAdvancingLevel || _uiState.value.screenState != ScreenState.LevelComplete) return
        isAdvancingLevel = true
        val nextLevel = _uiState.value.levelNumber + 1
        _uiState.update {
            it.copy(
                levelNumber = nextLevel,
                screenState = ScreenState.Loading
            )
        }
        startNewGame(activity)
    }

    fun returnToMainMenu(context: Context? = null) {
        if (_uiState.value.screenState == ScreenState.Gameplay) logLevelEnd("quit")
        if (context != null && _uiState.value.movesRemaining <= 0) {
            clearActiveSessionFromPrefs(context, _uiState.value.levelNumber)
        }
        val isFromLevelComplete = _uiState.value.screenState == ScreenState.LevelComplete
        val nextLevel = _uiState.value.levelNumber + 1
        _uiState.update { 
            it.copy(
                screenState = ScreenState.MainMenu,
                levelNumber = if (isFromLevelComplete) nextLevel else it.levelNumber,
                showOutofMovesDialog = false
            ) 
        }
    }

    fun watchRewardedAdForCoins(activity: Activity) {
        adManager.showRewarded(activity) { rewardAmount ->
            _uiState.update {
                it.copy(coins = it.coins + rewardAmount)
            }
            saveCoinsToPrefs(activity, _uiState.value.coins)
            val isPersian = LocaleHelper.isPersian(activity)
            val msg = if (isPersian) "+${LocaleHelper.formatNumber(rewardAmount, true)} سکه رایگان دریافت شد! ✨" else "+$rewardAmount Altın kazanıldı! ✨"
            showUserMessage(msg, MessageType.SUCCESS)
        }
        logAd("store_coins")
    }

    fun doubleLevelRewardWithAd(activity: Activity) {
        val bonus = _uiState.value.levelCompletedBonus
        if (bonus <= 0 || _uiState.value.isLevelRewardDoubled) {
            returnToMainMenu(activity)
            return
        }
        adManager.showRewarded(activity) { _ ->
            if (_uiState.value.isLevelRewardDoubled) return@showRewarded
            val prefs = activity.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
            levelsSinceLastAd = 0
            prefs.edit().putInt("levels_since_last_ad", 0).apply()

            _uiState.update {
                it.copy(
                    coins = it.coins + bonus,
                    isLevelRewardDoubled = true
                )
            }
            logAd("double_reward")
            saveCoinsToPrefs(activity, _uiState.value.coins)
            returnToMainMenu(activity)
        }
    }

    fun initPreferences(context: Context) {
        adManager.onToastMessage = { msg, isError ->
            showUserMessage(msg, if (isError) MessageType.ERROR else MessageType.INFO)
        }
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        levelsSinceLastAd = prefs.getInt("levels_since_last_ad", 0)
        val completedSet = mutableSetOf<Int>()
        
        val allPrefs = prefs.all
        for ((key, _) in allPrefs) {
            if (key.startsWith("level_") && key.endsWith("_completed")) {
                val levelNumStr = key.substring(6, key.length - 10)
                val levelNum = levelNumStr.toIntOrNull()
                if (levelNum != null) {
                    completedSet.add(levelNum)
                }
            }
        }
        
        val savedCoins = prefs.getInt("user_coins", 50)
        val isAdFree = prefs.getBoolean("is_ad_free", false)
        val freeUndoCount = prefs.getInt("free_undo_count", if (prefs.getBoolean("has_free_undo", false)) 1 else 0)
        val freeHintCount = prefs.getInt("free_hint_count", if (prefs.getBoolean("has_free_hint", false)) 1 else 0)
        val freeJokerCount = prefs.getInt("free_joker_count", if (prefs.getBoolean("has_free_joker", false)) 1 else 0)
        val isStarterPackPurchased = prefs.getBoolean("is_starter_pack_purchased", false)
        val dailyReward = DailyRewardManager.getDailyRewardState(context)
        _uiState.update { 
            it.copy(
                completedLevels = completedSet, 
                coins = savedCoins, 
                isAdFree = isAdFree,
                freeUndoCount = freeUndoCount,
                freeHintCount = freeHintCount,
                freeJokerCount = freeJokerCount,
                hasFreeUndo = freeUndoCount > 0,
                hasFreeHint = freeHintCount > 0,
                hasFreeJoker = freeJokerCount > 0,
                isStarterPackPurchased = isStarterPackPurchased,
                dailyRewardState = dailyReward,
                dailyRewardHasUnclaimed = dailyReward.isReadyToClaimToday,
            ) 
        }
    }


    fun claimDailyReward(activity: Activity, doubleReward: Boolean, onShowToast: (String) -> Unit = {}) {
        val isPersian = LocaleHelper.isPersian(activity)
        if (doubleReward) {
            adManager.showRewarded(activity) { _ ->
                executeDailyClaim(activity, doubleReward = true, isPersian = isPersian, onShowToast = onShowToast)
                logAd("daily_double")
            }
        } else {
            executeDailyClaim(activity, doubleReward = false, isPersian = isPersian, onShowToast = onShowToast)
        }
    }

    private fun executeDailyClaim(context: Context, doubleReward: Boolean, isPersian: Boolean, onShowToast: (String) -> Unit) {
        val awarded = DailyRewardManager.claimDailyReward(context, doubleReward)
        if (awarded > 0) {
            val newCoins = _uiState.value.coins + awarded
            val updatedDailyState = DailyRewardManager.getDailyRewardState(context)
            _uiState.update {
                it.copy(
                    coins = newCoins,
                    dailyRewardState = updatedDailyState,
                    dailyRewardHasUnclaimed = false
                )
            }
            saveCoinsToPrefs(context, newCoins)
            val msg = if (isPersian) "+${LocaleHelper.formatNumber(awarded, true)} سکه دریافت شد!\u200F" else "+$awarded Altın kazanıldı!"
            onShowToast(msg)
        }
    }

    fun openStore() {
        val current = _uiState.value.screenState
        val prev = if (current is ScreenState.Store) _uiState.value.previousScreenState else current
        _uiState.update {
            it.copy(
                previousScreenState = prev,
                screenState = ScreenState.Store,
                shouldAnimateDeal = false,
                showRestartDialog = false
            )
        }
    }

    fun closeStore() {
        _uiState.update { it.copy(screenState = it.previousScreenState) }
    }

    fun toggleStoreDialog(show: Boolean) {
        if (show) openStore() else closeStore()
    }


    fun addCoins(context: Context, amount: Int) {
        val newCoins = _uiState.value.coins + amount
        _uiState.update { it.copy(coins = newCoins) }
        saveCoinsToPrefs(context, newCoins)
    }

    fun claimThemeReward(context: Context, amount: Int) {
        if (amount <= 0) return
        addCoins(context, amount)
        val isPersian = LocaleHelper.isPersian(context)
        showUserMessage(
            if (isPersian) "+${LocaleHelper.formatNumber(amount, true)} سکه هدیه گرفتی! 🎨"
            else "+$amount Altın hediye kazandın! 🎨",
            MessageType.SUCCESS
        )
    }

    fun purchaseProduct(activity: Activity, sku: String) {
        InAppBillingManager.getInstance().startPurchase(
            activity = activity,
            sku = sku,
            onSuccess = { fulfilledSku ->
                fulfillPurchase(fulfilledSku, activity) { msg, type ->
                    showUserMessage(msg, type)
                }
            },
            onError = { errorMsg ->
                showUserMessage(errorMsg, MessageType.ERROR)
            }
        )
    }

    fun fulfillPurchase(
        sku: String,
        context: Context,
        onShowMessage: (String, MessageType) -> Unit = { msg, type -> showUserMessage(msg, type) }
    ) {
        Analytics.log("purchase", mapOf(
            "sku" to sku,
            "price_toman" to (MyketBillingConfig.ALL_PRODUCTS.find { it.sku == sku }?.priceTomans ?: 0),
            "level" to _uiState.value.levelNumber
        ))
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        val isPersian = LocaleHelper.isPersian(context)

        when (sku) {
            MyketBillingConfig.SKU_REMOVE_ADS -> {
                prefs.edit().putBoolean("is_ad_free", true).apply()
                _uiState.update { it.copy(isAdFree = true) }
                onShowMessage(
                    if (isPersian) "تبلیغات با موفقیت حذف شدند! 🎉" else "Reklamlar başarıyla kaldırıldı! 🎉",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_STARTER_PACK -> {
                val newCoins = _uiState.value.coins + 2000
                val newUndo = _uiState.value.freeUndoCount + 3
                val newHint = _uiState.value.freeHintCount + 3
                val newJoker = _uiState.value.freeJokerCount + 3

                prefs.edit()
                    .putBoolean("is_ad_free", true)
                    .putBoolean("is_starter_pack_purchased", true)
                    .putInt("user_coins", newCoins)
                    .putInt("free_undo_count", newUndo)
                    .putInt("free_hint_count", newHint)
                    .putInt("free_joker_count", newJoker)
                    .putBoolean("has_free_undo", newUndo > 0)
                    .putBoolean("has_free_hint", newHint > 0)
                    .putBoolean("has_free_joker", newJoker > 0)
                    .apply()

                _uiState.update {
                    it.copy(
                        coins = newCoins,
                        isAdFree = true,
                        isStarterPackPurchased = true,
                        freeUndoCount = newUndo,
                        freeHintCount = newHint,
                        freeJokerCount = newJoker,
                        hasFreeUndo = newUndo > 0,
                        hasFreeHint = newHint > 0,
                        hasFreeJoker = newJoker > 0
                    )
                }
                onShowMessage(
                    if (isPersian) "بسته شروع با موفقیت فعال شد! ۲۰۰۰ سکه + ۳ کارت کمکی از هر کدام + حذف تبلیغات 🎁" else "Başlangıç paketi başarıyla yüklendi! 🎁",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_BUNDLE_MEGA -> {
                val newCoins = _uiState.value.coins + 4000
                val newUndo = _uiState.value.freeUndoCount + 4
                val newHint = _uiState.value.freeHintCount + 4
                val newJoker = _uiState.value.freeJokerCount + 4

                prefs.edit()
                    .putInt("user_coins", newCoins)
                    .putInt("free_undo_count", newUndo)
                    .putInt("free_hint_count", newHint)
                    .putInt("free_joker_count", newJoker)
                    .putBoolean("has_free_undo", true)
                    .putBoolean("has_free_hint", true)
                    .putBoolean("has_free_joker", true)
                    .apply()

                _uiState.update {
                    it.copy(
                        coins = newCoins,
                        freeUndoCount = newUndo,
                        freeHintCount = newHint,
                        freeJokerCount = newJoker,
                        hasFreeUndo = true,
                        hasFreeHint = true,
                        hasFreeJoker = true
                    )
                }
                onShowMessage(
                    if (isPersian) "بسته مگا فعال شد! ۴۰۰۰ سکه + ۴ کارت کمکی از هر کدام 🌟" else "Mega paket yüklendi! 🌟",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_BUNDLE_SPECIAL -> {
                val newCoins = _uiState.value.coins + 1000
                val newUndo = _uiState.value.freeUndoCount + 2
                val newHint = _uiState.value.freeHintCount + 2
                val newJoker = _uiState.value.freeJokerCount + 2

                prefs.edit()
                    .putInt("user_coins", newCoins)
                    .putInt("free_undo_count", newUndo)
                    .putInt("free_hint_count", newHint)
                    .putInt("free_joker_count", newJoker)
                    .putBoolean("has_free_undo", true)
                    .putBoolean("has_free_hint", true)
                    .putBoolean("has_free_joker", true)
                    .apply()

                _uiState.update {
                    it.copy(
                        coins = newCoins,
                        freeUndoCount = newUndo,
                        freeHintCount = newHint,
                        freeJokerCount = newJoker,
                        hasFreeUndo = true,
                        hasFreeHint = true,
                        hasFreeJoker = true
                    )
                }
                onShowMessage(
                    if (isPersian) "بسته ویژه فعال شد! ۱۰۰۰ سکه + ۲ کارت کمکی از هر کدام ⚡" else "Süper paket yüklendi! ⚡",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_BUNDLE_ECONOMY -> {
                val newCoins = _uiState.value.coins + 500
                val newUndo = _uiState.value.freeUndoCount + 1
                val newHint = _uiState.value.freeHintCount + 1
                val newJoker = _uiState.value.freeJokerCount + 1

                prefs.edit()
                    .putInt("user_coins", newCoins)
                    .putInt("free_undo_count", newUndo)
                    .putInt("free_hint_count", newHint)
                    .putInt("free_joker_count", newJoker)
                    .putBoolean("has_free_undo", true)
                    .putBoolean("has_free_hint", true)
                    .putBoolean("has_free_joker", true)
                    .apply()

                _uiState.update {
                    it.copy(
                        coins = newCoins,
                        freeUndoCount = newUndo,
                        freeHintCount = newHint,
                        freeJokerCount = newJoker,
                        hasFreeUndo = true,
                        hasFreeHint = true,
                        hasFreeJoker = true
                    )
                }
                onShowMessage(
                    if (isPersian) "بسته اقتصادی فعال شد! ۵۰۰ سکه + ۱ کارت کمکی از هر کدام ✨" else "Avantaj paketi yüklendi! ✨",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_COINS_500 -> {
                addCoins(context, 500)
                onShowMessage(
                    if (isPersian) "۵۰۰ سکه به حساب شما افزوده شد! 🪙" else "500 Altın eklendi! 🪙",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_COINS_1200 -> {
                addCoins(context, 1200)
                onShowMessage(
                    if (isPersian) "۱۲۰۰ سکه به حساب شما افزوده شد! 🪙" else "1200 Altın eklendi! 🪙",
                    MessageType.SUCCESS
                )
            }
            MyketBillingConfig.SKU_COINS_3000 -> {
                addCoins(context, 3000)
                onShowMessage(
                    if (isPersian) "۳۰۰۰ سکه به حساب شما افزوده شد! 🪙" else "3000 Altın eklendi! 🪙",
                    MessageType.SUCCESS
                )
            }
            else -> {
                Log.w("GameViewModel", "Unknown SKU fulfilled: $sku")
            }
        }
    }

    fun restorePurchases(context: Context) {
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        InAppBillingManager.getInstance().initialize(context) { ownedSkus ->
            var changes = false
            if (ownedSkus.contains(MyketBillingConfig.SKU_REMOVE_ADS)) {
                prefs.edit().putBoolean("is_ad_free", true).apply()
                _uiState.update { it.copy(isAdFree = true) }
                changes = true
            }
            if (ownedSkus.contains(MyketBillingConfig.SKU_STARTER_PACK)) {
                prefs.edit().putBoolean("is_ad_free", true).putBoolean("is_starter_pack_purchased", true).apply()
                _uiState.update { it.copy(isAdFree = true, isStarterPackPurchased = true) }
                changes = true
            }
            if (changes) {
                val isPersian = LocaleHelper.isPersian(context)
                showUserMessage(
                    if (isPersian) "خریدهای قبلی شما با موفقیت بازیابی شدند! ✅" else "Satın alımlarınız geri yüklendi! ✅",
                    MessageType.SUCCESS
                )
            }
        }
    }


    private fun saveCoinsToPrefs(context: Context, newCoins: Int) {
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("user_coins", newCoins).apply()
    }

    private fun saveCompletedLevelsToPrefs(context: Context, completedLevels: Set<Int>) {
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        completedLevels.forEach { lvl ->
            editor.putBoolean("level_${lvl}_completed", true)
        }
        editor.apply()
    }

    fun playLevel(levelNum: Int, activity: Activity) {
        _uiState.update { it.copy(levelNumber = levelNum, screenState = ScreenState.Loading) }
        val session = getSavedSession(activity, levelNum)
        if (session != null && session.movesRemaining > 0) {
            undoStack.clear()
            val prefs = activity.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
            val isUndoUnlocked = session.levelNumber >= 4
            val isHintUnlocked = session.levelNumber >= 8
            val isJokerUnlocked = session.levelNumber >= 10
            val freeUndoCount = prefs.getInt("free_undo_count", if (prefs.getBoolean("has_free_undo", false)) 1 else 0)
            val freeHintCount = prefs.getInt("free_hint_count", if (prefs.getBoolean("has_free_hint", false)) 1 else 0)
            val freeJokerCount = prefs.getInt("free_joker_count", if (prefs.getBoolean("has_free_joker", false)) 1 else 0)
            val isStarterPackPurchased = prefs.getBoolean("is_starter_pack_purchased", false)

            viewModelScope.launch {
                delay(700L)
                _uiState.update {
                    it.copy(
                        levelNumber = session.levelNumber,
                        levelData = session.levelData,
                        foundationSlots = session.foundationSlots,
                        tableauPiles = session.tableauPiles,
                        stockPile = session.stockPile,
                        wastePile = session.wastePile,
                        score = session.score,
                        movesRemaining = session.movesRemaining,
                        totalWordsToMatch = session.levelData.targetWords.size,
                        totalMatchedWordsCount = session.totalMatchedWordsCount,
                        screenState = ScreenState.Gameplay,
                        shouldAnimateDeal = false,
                        selectedCardId = null,
                        shakingCardId = null,
                        showOutofMovesDialog = false,
                        isUndoUnlocked = isUndoUnlocked,
                        isHintUnlocked = isHintUnlocked,
                        isJokerUnlocked = isJokerUnlocked,
                        freeUndoCount = freeUndoCount,
                        freeHintCount = freeHintCount,
                        freeJokerCount = freeJokerCount,
                        hasFreeUndo = freeUndoCount > 0,
                        hasFreeHint = freeHintCount > 0,
                        hasFreeJoker = freeJokerCount > 0,
                        isStarterPackPurchased = isStarterPackPurchased,
                        activeTutorial = when {
                            session.levelNumber == 1 && !prefs.getBoolean("tutorial_lvl1_completed", false) ->
                                TutorialType.LEVEL_1_GUIDE
                            session.levelNumber == 2 && !prefs.getBoolean("tutorial_lvl2_completed", false) &&
                                    session.levelData.targetCategories.firstOrNull()?.id?.startsWith("tut2_") == true ->
                                TutorialType.LEVEL_2_GUIDE
                            else -> null
                        }
                    )
                }
                levelStartMs = System.currentTimeMillis()
                Analytics.log("level_start", mapOf(
                    "level" to session.levelNumber,
                    "difficulty" to session.levelData.difficulty,
                    "moves" to session.movesRemaining,
                    "resumed" to true
                ))
            }
        } else {
            clearActiveSessionFromPrefs(activity, levelNum)
            startNewGame(activity)
        }
    }

    private fun saveActiveSessionToPrefs(context: Context) {
        val state = _uiState.value
        val levelData = state.levelData ?: return
        if (state.movesRemaining <= 0) {
            clearActiveSessionFromPrefs(context, state.levelNumber)
            return
        }
        val session = SavedGameSession(
            levelNumber = state.levelNumber,
            levelData = levelData,
            foundationSlots = state.foundationSlots,
            tableauPiles = state.tableauPiles,
            stockPile = state.stockPile,
            wastePile = state.wastePile,
            score = state.score,
            movesRemaining = state.movesRemaining,
            totalMatchedWordsCount = state.totalMatchedWordsCount
        )
        try {
            val jsonString = Json.encodeToString(session)
            val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
            prefs.edit().putString("active_game_session_${state.levelNumber}", jsonString).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun clearActiveSessionFromPrefs(context: Context, levelNum: Int) {
        try {
            val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
            prefs.edit().remove("active_game_session_$levelNum").apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getSavedSession(context: Context, levelNum: Int): SavedGameSession? {
        val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
        val jsonString = prefs.getString("active_game_session_$levelNum", null) ?: return null
        return try {
            Json.decodeFromString<SavedGameSession>(jsonString)
        } catch (e: Exception) {
            null
        }
    }

    private fun pushToUndoStack() {
        val state = _uiState.value
        val levelData = state.levelData ?: return
        if (undoStack.size >= 10) {
            undoStack.removeAt(0)
        }
        undoStack.add(
            SavedGameSession(
                levelNumber = state.levelNumber,
                levelData = levelData,
                foundationSlots = state.foundationSlots.map { it.copy() },
                tableauPiles = state.tableauPiles.map { col -> col.map { it.copy() } },
                stockPile = state.stockPile.map { it.copy() },
                wastePile = state.wastePile.map { it.copy() },
                score = state.score,
                movesRemaining = state.movesRemaining,
                totalMatchedWordsCount = state.totalMatchedWordsCount
            )
        )
    }

    fun undoLastMove(context: Context, onShowToast: (String) -> Unit) {
        val isPersian = LocaleHelper.isPersian(context)
        if (!_uiState.value.isUndoUnlocked) {
            onShowToast(if (isPersian) "قابلیت بازگشت در مرحله ۴ باز می‌شود!\u200F" else "Geri Al özelliği 4. seviyede açılır!")
            return
        }
        if (_uiState.value.movesRemaining <= 0 || _uiState.value.showOutofMovesDialog) {
            checkMovesRemaining()
            return
        }
        if (undoStack.isEmpty()) {
            onShowToast(if (isPersian) "حرکتی برای بازگشت وجود ندارد!\u200F" else "Geri alınacak hamle yok!")
            return
        }
        val state = _uiState.value
        val isFree = state.hasFreeUndo && state.freeUndoCount > 0
        if (!isFree && state.coins < 50) {
            showCoinShortage(CoinPurpose.UNDO) ; return
        }
        val prevSession = undoStack.removeAt(undoStack.size - 1)
        val newCoins = if (isFree) state.coins else maxOf(0, state.coins - 50)
        val newUndoCount = if (isFree) maxOf(0, state.freeUndoCount - 1) else state.freeUndoCount
        _uiState.update {
            it.copy(
                levelNumber = prevSession.levelNumber,
                levelData = prevSession.levelData,
                foundationSlots = prevSession.foundationSlots,
                tableauPiles = prevSession.tableauPiles,
                stockPile = prevSession.stockPile,
                wastePile = prevSession.wastePile,
                score = prevSession.score,
                movesRemaining = prevSession.movesRemaining,
                totalMatchedWordsCount = prevSession.totalMatchedWordsCount,
                coins = newCoins,
                freeUndoCount = newUndoCount,
                hasFreeUndo = newUndoCount > 0,
                selectedCardId = null,
                shakingCardId = null
            )
        }
        Analytics.log("booster_use", mapOf("type" to "undo", "free" to isFree, "level" to prevSession.levelNumber))
        if (isFree) {
            val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .putInt("free_undo_count", newUndoCount)
                .putBoolean("has_free_undo", newUndoCount > 0)
                .apply()
        }
        saveCoinsToPrefs(context, _uiState.value.coins)
        saveActiveSessionToPrefs(context)
        val toastMsg = if (isFree) {
            if (isPersian) "حرکت با استفاده از هدیه رایگان بازگردانده شد! 🎁\u200F" else "Geri alma ücretsiz kullanıldı! 🎁"
        } else {
            if (isPersian) "حرکت بازگردانده شد! (-۵۰ 🪙)\u200F" else "Geri alındı! (-50 🪙)"
        }
        onShowToast(toastMsg)
    }

    fun showHint(context: Context, onShowToast: (String) -> Unit) {
        val isPersian = LocaleHelper.isPersian(context)
        if (!_uiState.value.isHintUnlocked) {
            onShowToast(if (isPersian) "قابلیت راهنما در مرحله ۸ (سخت) باز می‌شود!\u200F" else "İpucu özelliği 8. seviyede açılır!")
            return
        }
        if (_uiState.value.movesRemaining <= 0 || _uiState.value.showOutofMovesDialog) {
            checkMovesRemaining()
            return
        }
        val state = _uiState.value
        val isFree = state.hasFreeHint && state.freeHintCount > 0
        if (!isFree && state.coins < 50) {
            showCoinShortage(CoinPurpose.HINT) ; return
        }

        val hint = findPossibleMove()
        if (hint != null) {
            val newCoins = if (isFree) state.coins else maxOf(0, state.coins - 50)
            val newHintCount = if (isFree) maxOf(0, state.freeHintCount - 1) else state.freeHintCount
            _uiState.update {
                it.copy(
                    hintedCardId = hint.first,
                    hintedTargetId = hint.second,
                    coins = newCoins,
                    freeHintCount = newHintCount,
                    hasFreeHint = newHintCount > 0
                )
            }
            Analytics.log("booster_use", mapOf("type" to "hint", "free" to isFree, "level" to _uiState.value.levelNumber))
            if (isFree) {
                val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putInt("free_hint_count", newHintCount)
                    .putBoolean("has_free_hint", newHintCount > 0)
                    .apply()
            }
            saveCoinsToPrefs(context, _uiState.value.coins)
            viewModelScope.launch {
                delay(4000)
                _uiState.update {
                    it.copy(
                        hintedCardId = null,
                        hintedTargetId = null
                    )
                }
            }
            if (isFree) {
                onShowToast(if (isPersian) "راهنمایی رایگان فعال شد! 🎁\u200F" else "Ücretsiz ipucu kullanıldı! 🎁")
            } else if (hint.first == "stock_pile") {
                onShowToast(if (isPersian) "روی دسته کارت بزنید و کارت بکشید! (-۵۰ 🪙)\u200F" else "Desteden kart çekin! (-50 🪙)")
            } else {
                onShowToast(if (isPersian) "کارت و جایگاه مناسب با رنگ طلایی درخشان مشخص شدند! (-۵۰ 🪙)\u200F" else "Kart ve hedef altın çerçeveyle gösterildi! (-50 🪙)")
            }
        } else {
            onShowToast(if (isPersian) "هیچ حرکتی ممکن نیست! می‌توانید از جوکر استفاده کنید.\u200F" else "Hamle kalmadı! Joker kartını deneyin.")
        }
    }

    fun useJoker(context: Context, onShowToast: (String) -> Unit) {
        val isPersian = LocaleHelper.isPersian(context)
        if (!_uiState.value.isJokerUnlocked) {
            onShowToast(if (isPersian) "کارت جوکر در مرحله ۱۰ (خیلی سخت) باز می‌شود!\u200F" else "Joker kartı 10. seviyede açılır!")
            return
        }
        if (_uiState.value.movesRemaining <= 0 || _uiState.value.showOutofMovesDialog) {
            checkMovesRemaining()
            return
        }
        val state = _uiState.value
        val isFree = state.hasFreeJoker && state.freeJokerCount > 0
        if (!isFree && state.coins < 200) {
            showCoinShortage(CoinPurpose.JOKER) ; return
        }

        pushToUndoStack()

        val jokerCard = SolitaireCard(
            id = "joker_${System.currentTimeMillis()}",
            text = if (isPersian) "جوکر" else "JOKER",
            categoryId = "joker_wildcard",
            isCategory = false,
            isFaceUp = true,
            word = Word("joker_word_${System.currentTimeMillis()}", "joker_wildcard", if (isPersian) "جوکر" else "JOKER", "Kolay")
        )

        val newWaste = state.wastePile + jokerCard
        val newCoins = if (isFree) state.coins else maxOf(0, state.coins - 200)
        val newJokerCount = if (isFree) maxOf(0, state.freeJokerCount - 1) else state.freeJokerCount

        _uiState.update {
            it.copy(
                wastePile = newWaste,
                coins = newCoins,
                freeJokerCount = newJokerCount,
                hasFreeJoker = newJokerCount > 0
            )
        }
        Analytics.log("booster_use", mapOf("type" to "joker", "free" to isFree, "level" to _uiState.value.levelNumber))

        if (isFree) {
            val prefs = context.getSharedPreferences("kelime_solitaire_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .putInt("free_joker_count", newJokerCount)
                .putBoolean("has_free_joker", newJokerCount > 0)
                .apply()
        }

        saveCoinsToPrefs(context, _uiState.value.coins)
        saveActiveSessionToPrefs(context)
        val toastMsg = if (isFree) {
            if (isPersian) "کارت جوکر با هدیه رایگان کشیده شد! 🃏🎁\u200F" else "Ücretsiz Joker kartı çekildi! 🃏🎁"
        } else {
            if (isPersian) "کارت جوکر کشیده شد! (-۲۰۰ 🪙)\u200F" else "Joker kartı çekildi! (-200 🪙)"
        }
        onShowToast(toastMsg)
    }

    private fun findPossibleMove(): Pair<String, String>? {
        val state = _uiState.value

        // 1. DIRECT MATCHES TO FOUNDATION
        // A) Category cards in Tableau to empty Foundation slot
        val emptySlot = state.foundationSlots.firstOrNull { it.activeCategory == null }
        if (emptySlot != null) {
            for (col in state.tableauPiles) {
                val catCard = col.find { it.isFaceUp && it.isCategory }
                if (catCard != null) {
                    return Pair(catCard.id, "slot_${emptySlot.id}")
                }
            }
            val wasteTop = state.wastePile.lastOrNull()
            if (wasteTop != null && wasteTop.isCategory) {
                return Pair(wasteTop.id, "slot_${emptySlot.id}")
            }
        }

        // B) Word cards in Tableau to active Foundation slot
        for (col in state.tableauPiles) {
            val faceUpCards = col.filter { it.isFaceUp }
            if (faceUpCards.isEmpty()) continue

            val topCard = faceUpCards.lastOrNull()
            if (topCard != null && !topCard.isCategory) {
                for (slot in state.foundationSlots) {
                    if (slot.activeCategory != null && topCard.categoryId == slot.activeCategory.id) {
                        return Pair(topCard.id, "slot_${slot.id}")
                    }
                }
            }

            // Check if full face-up group can move to active slot
            val firstFaceUp = faceUpCards.firstOrNull()
            if (firstFaceUp != null && !firstFaceUp.isCategory) {
                for (slot in state.foundationSlots) {
                    if (slot.activeCategory != null && firstFaceUp.categoryId == slot.activeCategory.id) {
                        val allMatch = faceUpCards.all { it.categoryId == slot.activeCategory.id }
                        if (allMatch) {
                            return Pair(firstFaceUp.id, "slot_${slot.id}")
                        }
                    }
                }
            }
        }

        // C) Waste card to active Foundation slot
        val wasteTop = state.wastePile.lastOrNull()
        if (wasteTop != null && !wasteTop.isCategory) {
            for (slot in state.foundationSlots) {
                if (slot.activeCategory != null && wasteTop.categoryId == slot.activeCategory.id) {
                    return Pair(wasteTop.id, "slot_${slot.id}")
                }
            }
        }

        // 2. TABLEAU-TO-TABLEAU MOVES
        for (sourceIdx in 0..3) {
            val sourceCol = state.tableauPiles[sourceIdx]
            val faceUpCards = sourceCol.filter { it.isFaceUp }
            if (faceUpCards.isEmpty()) continue

            val firstFaceUp = faceUpCards.first()

            for (targetIdx in 0..3) {
                if (sourceIdx == targetIdx) continue
                val targetCol = state.tableauPiles[targetIdx]

                if (targetCol.isEmpty()) {
                    // Moving to empty column is high priority if it uncovers a face-down card
                    val hasFaceDown = sourceCol.any { !it.isFaceUp }
                    if (hasFaceDown) {
                        return Pair(firstFaceUp.id, "col_$targetIdx")
                    }
                } else {
                    val targetBottom = targetCol.last()
                    if (targetBottom.isFaceUp && !targetBottom.isCategory) {
                        val canStack = firstFaceUp.categoryId == targetBottom.categoryId || 
                                       firstFaceUp.categoryId == "joker_wildcard" || 
                                       targetBottom.categoryId == "joker_wildcard"
                        if (canStack) {
                            return Pair(firstFaceUp.id, "col_$targetIdx")
                        }
                    }
                }
            }

            // Also check moving just the last card of sourceCol if group has > 1 card
            if (faceUpCards.size > 1) {
                val lastCard = faceUpCards.last()
                for (targetIdx in 0..3) {
                    if (sourceIdx == targetIdx) continue
                    val targetCol = state.tableauPiles[targetIdx]
                    if (targetCol.isNotEmpty()) {
                        val targetBottom = targetCol.last()
                        if (targetBottom.isFaceUp && !targetBottom.isCategory) {
                            val canStack = lastCard.categoryId == targetBottom.categoryId || 
                                           lastCard.categoryId == "joker_wildcard" || 
                                           targetBottom.categoryId == "joker_wildcard"
                            if (canStack) {
                                return Pair(lastCard.id, "col_$targetIdx")
                            }
                        }
                    }
                }
            }
        }

        // 3. WASTE-TO-TABLEAU MOVES
        if (wasteTop != null) {
            for (targetIdx in 0..3) {
                val targetCol = state.tableauPiles[targetIdx]
                if (targetCol.isEmpty()) {
                    return Pair(wasteTop.id, "col_$targetIdx")
                } else {
                    val targetBottom = targetCol.last()
                    if (targetBottom.isFaceUp && !targetBottom.isCategory) {
                        val canStack = wasteTop.categoryId == targetBottom.categoryId || 
                                       wasteTop.categoryId == "joker_wildcard" || 
                                       targetBottom.categoryId == "joker_wildcard"
                        if (canStack) {
                            return Pair(wasteTop.id, "col_$targetIdx")
                        }
                    }
                }
            }
        }

        // 4. DRAW FROM STOCK PILE
        if (state.stockPile.isNotEmpty() || state.wastePile.isNotEmpty()) {
            return Pair("stock_pile", "stock_pile")
        }

        return null
    }

    fun acceptDefeat(context: Context) {
        logLevelEnd("fail")
        Analytics.log("out_of_moves_choice", mapOf("choice" to "giveup", "level" to _uiState.value.levelNumber))
        clearActiveSessionFromPrefs(context, _uiState.value.levelNumber)
        _uiState.update { it.copy(showOutofMovesDialog = false, screenState = ScreenState.MainMenu) }
    }
    private var updateChecked = false

    fun checkForUpdate(context: Context) {
        if (updateChecked) return
        updateChecked = true
        PlatformUpdater.checkForUpdate(context) { available ->
            if (available) {
                _uiState.update { it.copy(showUpdateDialog = true) }
                Analytics.log("update_prompt_shown")
            }
        }
    }

    fun startUpdate(context: Context) {
        Analytics.log("update_click")
        _uiState.update { it.copy(showUpdateDialog = false) }
        PlatformUpdater.startUpdate(context)
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }
}
