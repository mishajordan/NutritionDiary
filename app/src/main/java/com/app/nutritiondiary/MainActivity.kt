package com.app.nutritiondiary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.app.nutritiondiary.data.ProfileRepository
import com.app.nutritiondiary.data.local.entity.UserEntity
import com.app.nutritiondiary.domain.model.UserProfile
import com.app.nutritiondiary.ui.auth.LoginScreen
import com.app.nutritiondiary.ui.auth.RegisterScreen
import com.app.nutritiondiary.ui.diary.AddDishScreen
import com.app.nutritiondiary.ui.diary.DiaryScreen
import com.app.nutritiondiary.ui.dietologist.DietologistScreen
import com.app.nutritiondiary.ui.dietologist.DietologistViewModel
import com.app.nutritiondiary.ui.profile.ProfileScreen
import com.app.nutritiondiary.ui.survey.SurveyScreen
import com.app.nutritiondiary.ui.theme.NutritionDiaryTheme
import kotlinx.coroutines.launch
import java.util.Calendar

private fun getTodayStartMillis(): Long =
    Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = NutritionDiaryApp.database
        val userDao = db.userDao()
        val repository = ProfileRepository(db.userProfileDao())
        val chatDao = db.chatDao()
        val aiMealPlanDao = db.aiMealPlanDao()
        val dishDao = db.dishDao()
        val diaryDao = db.diaryDao()
        val gigaChatApi = com.app.nutritiondiary.data.remote.RetrofitClient.gigaChatApi

        setContent {
            NutritionDiaryTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val scope = rememberCoroutineScope()
                    var currentUserId by remember { mutableStateOf<Long?>(null) }
                    var authScreen by remember { mutableStateOf("login") }
                    var authError by remember { mutableStateOf<String?>(null) }
                    var profile by remember { mutableStateOf<UserProfile?>(null) }
                    var calories by remember { mutableDoubleStateOf(0.0) }
                    var isLoading by remember { mutableStateOf(false) }
                    var isEditingProfile by remember { mutableStateOf(false) }

                    LaunchedEffect(currentUserId) {
                        val uid = currentUserId
                        if (uid != null) {
                            isLoading = true
                            val saved = repository.getProfile(uid)
                            if (saved != null) {
                                profile = saved.first
                                calories = saved.second
                            } else {
                                profile = null
                                calories = 0.0
                            }
                            isLoading = false
                        }
                    }

                    if (isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (currentUserId == null) {
                        if (authScreen == "login") {
                            LoginScreen(
                                onLogin = { username: String, password: String ->
                                    scope.launch {
                                        val user = userDao.getUser(username, password)
                                        if (user != null) {
                                            currentUserId = user.id
                                            authError = null
                                        } else {
                                            authError = "Неверный логин или пароль"
                                        }
                                    }
                                },
                                onNavigateToRegister = {
                                    authScreen = "register"
                                    authError = null
                                },
                                errorMessage = authError
                            )
                        } else {
                            RegisterScreen(
                                onRegister = { username: String, password: String ->
                                    scope.launch {
                                        val existing = userDao.getUserByUsername(username)
                                        if (existing != null) {
                                            authError = "Пользователь с таким логином уже существует"
                                        } else {
                                            val newUser = UserEntity(username = username, password = password)
                                            val newId = userDao.insert(newUser)
                                            currentUserId = newId
                                            authError = null
                                        }
                                    }
                                },
                                onNavigateToLogin = {
                                    authScreen = "login"
                                    authError = null
                                },
                                errorMessage = authError
                            )
                        }
                    } else if (profile == null || isEditingProfile) {
                        SurveyScreen(
                            initialProfile = if (isEditingProfile) profile else null,
                            initialTargetCalories = if (isEditingProfile) calories else null,
                            onProfileSaved = { savedProfile, targetCalories ->
                                scope.launch {
                                    repository.saveProfile(savedProfile, targetCalories, currentUserId!!)
                                    profile = savedProfile
                                    calories = targetCalories
                                    isEditingProfile = false
                                }
                            }
                        )
                    } else {
                        MainScreenWithNav(
                            userId = currentUserId!!,
                            profile = profile!!,
                            calories = calories,
                            onEditProfile = { isEditingProfile = true },
                            onLogout = { currentUserId = null },
                            chatDao = chatDao,
                            aiMealPlanDao = aiMealPlanDao,
                            dishDao = dishDao,
                            diaryDao = diaryDao,
                            gigaChatApi = gigaChatApi
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MainScreenWithNav(
    userId: Long,
    profile: UserProfile,
    calories: Double,
    onEditProfile: () -> Unit,
    onLogout: () -> Unit,
    chatDao: com.app.nutritiondiary.data.local.dao.ChatDao,
    aiMealPlanDao: com.app.nutritiondiary.data.local.dao.AiMealPlanDao,
    dishDao: com.app.nutritiondiary.data.local.dao.DishDao,
    diaryDao: com.app.nutritiondiary.data.local.dao.DiaryDao,
    gigaChatApi: com.app.nutritiondiary.data.remote.GigaChatApi
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDish by remember { mutableStateOf(false) }

    val dietologistViewModel = remember {
        DietologistViewModel(
            userId = userId,
            chatDao = chatDao,
            aiMealPlanDao = aiMealPlanDao,
            dishDao = dishDao,
            diaryDao = diaryDao,
            api = gigaChatApi
        )
    }

    val aiPlans by aiMealPlanDao.getAllForUser(userId).collectAsState(initial = emptyList())

    var diaryEntries by remember { mutableStateOf<List<com.app.nutritiondiary.data.local.entity.DiaryEntryEntity>>(emptyList()) }
    var dishes by remember { mutableStateOf<List<com.app.nutritiondiary.data.local.entity.DishEntity>>(emptyList()) }
    var dayStats by remember { mutableStateOf<com.app.nutritiondiary.data.local.dao.DiaryDao.DayStats?>(null) }

    LaunchedEffect(selectedTab, showAddDish) {
        if (selectedTab == 1 || showAddDish) {
            val dayStart = getTodayStartMillis()
            dishes = dishDao.getAllDishes()
            diaryEntries = diaryDao.getEntriesForDay(dayStart, userId)
            dayStats = diaryDao.getDayStats(dayStart, userId)
        }
    }

    val entryDishPairs = remember(diaryEntries, dishes) {
        diaryEntries.mapNotNull { entry ->
            val dish = dishes.find { it.id == entry.dishId }
            dish?.let { entry to it }
        }
    }

    val currentCalories = dayStats?.totalCalories ?: 0.0
    val currentProtein = dayStats?.totalProtein ?: 0.0
    val currentFat = dayStats?.totalFat ?: 0.0
    val currentCarbs = dayStats?.totalCarbs ?: 0.0

    val scope = rememberCoroutineScope()

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(onClick = { showAddDish = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить блюдо")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                val tabs = listOf(
                    "Профиль" to Icons.Default.Person,
                    "Дневник" to Icons.Default.DateRange,
                    "ИИ-диетолог" to Icons.AutoMirrored.Filled.List
                )
                tabs.forEachIndexed { index, (title, icon) ->
                    NavigationBarItem(
                        icon = { Icon(icon, contentDescription = title) },
                        label = { Text(title) },
                        selected = selectedTab == index,
                        onClick = { selectedTab = index }
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            when (selectedTab) {
                0 -> ProfileScreen(
                    profile = profile,
                    targetCalories = calories,
                    onEditClick = onEditProfile,
                    onLogoutClick = onLogout,
                    modifier = Modifier.fillMaxSize()
                )
                1 -> DiaryScreen(
                    userId = userId,
                    targetCalories = calories,
                    entries = entryDishPairs,
                    aiPlans = aiPlans.filter { !it.isSavedToDiary },
                    currentCalories = currentCalories,
                    currentProtein = currentProtein,
                    currentFat = currentFat,
                    currentCarbs = currentCarbs,
                    onDeleteClick = { entryId ->
                        scope.launch {
                            val dayStart = getTodayStartMillis()
                            val today = java.time.LocalDate.now().toString()

                            diaryDao.deleteEntry(entryId, userId)

                            diaryEntries = diaryDao.getEntriesForDay(dayStart, userId)
                            dayStats = diaryDao.getDayStats(dayStart, userId)

                            if (diaryEntries.isEmpty()) {
                                aiMealPlanDao.deleteByDate(today, userId)
                            }
                        }
                    }
                )
                2 -> DietologistScreen(
                    viewModel = dietologistViewModel,
                    userProfile = profile,
                    targetCalories = calories
                )
            }
        }
    }

    if (showAddDish) {
        AddDishScreen(
            dishes = dishes,
            onAdd = { dish, grams, mealType ->
                scope.launch {
                    val dayStart = getTodayStartMillis()

                    diaryDao.addEntry(
                        com.app.nutritiondiary.data.local.entity.DiaryEntryEntity(
                            userId = userId,
                            date = dayStart,
                            dishId = dish.id,
                            grams = grams,
                            mealType = mealType
                        )
                    )
                    diaryEntries = diaryDao.getEntriesForDay(dayStart, userId)
                    dayStats = diaryDao.getDayStats(dayStart, userId)
                }
                showAddDish = false
            },
            onBack = { showAddDish = false }
        )
    }
}