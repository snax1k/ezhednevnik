package com.snax1k.chekki.ui.navigation

import android.content.Intent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.snax1k.chekki.ChekkiApplication
import com.snax1k.chekki.R
import com.snax1k.chekki.data.db.AttachmentEntity
import com.snax1k.chekki.ui.priority.suggestedPriorityColorCode
import com.snax1k.chekki.ui.priority.priorityColorCode
import com.snax1k.chekki.ui.priority.PriorityLevelsViewModel
import com.snax1k.chekki.ui.priority.PriorityLevelsScreen
import com.snax1k.chekki.ui.priority.PriorityLevelSheet
import com.snax1k.chekki.data.DeletedPriorityLevel
import com.snax1k.chekki.data.DeletedCategory
import com.snax1k.chekki.data.DeletedHabit
import com.snax1k.chekki.data.DeletedTask
import com.snax1k.chekki.data.MovedTask
import com.snax1k.chekki.ui.addtask.AddTaskSheet
import com.snax1k.chekki.ui.addtask.AddTaskViewModel
import com.snax1k.chekki.ui.calendar.CalendarScreen
import com.snax1k.chekki.ui.calendar.CalendarViewModel
import com.snax1k.chekki.ui.category.CategoriesScreen
import com.snax1k.chekki.ui.search.SearchScreen
import com.snax1k.chekki.ui.search.SearchViewModel
import com.snax1k.chekki.ui.stats.StatsScreen
import com.snax1k.chekki.ui.stats.StatsViewModel
import com.snax1k.chekki.ui.category.CategoriesViewModel
import com.snax1k.chekki.ui.category.CategoryEditorViewModel
import com.snax1k.chekki.ui.category.CategorySheet
import com.snax1k.chekki.ui.category.CategoryTasksScreen
import com.snax1k.chekki.ui.category.CategoryTasksViewModel
import com.snax1k.chekki.ui.components.AboveFloatingButtons
import com.snax1k.chekki.ui.group.GroupScreen
import com.snax1k.chekki.ui.group.GroupViewModel
import com.snax1k.chekki.ui.habit.HabitCardSheet
import com.snax1k.chekki.ui.habit.HabitCardViewModel
import com.snax1k.chekki.ui.habit.HabitEditorViewModel
import com.snax1k.chekki.ui.habit.HabitSheet
import com.snax1k.chekki.ui.habit.HabitsScreen
import com.snax1k.chekki.ui.habit.HabitsViewModel
import com.snax1k.chekki.ui.main.MainScreen
import com.snax1k.chekki.ui.main.MainMenuSheet
import com.snax1k.chekki.ui.main.TaskReminderSettings
import com.snax1k.chekki.ui.main.UpdateMenuState
import com.snax1k.chekki.ui.update.UpdateBanner
import com.snax1k.chekki.ui.main.MainViewModel
import com.snax1k.chekki.ui.oldapp.ImportScreen
import com.snax1k.chekki.ui.oldapp.ImportViewModel
import com.snax1k.chekki.ui.main.QuickEntry
import com.snax1k.chekki.ui.main.TaskGroup
import com.snax1k.chekki.ui.task.TaskScreen
import com.snax1k.chekki.ui.task.TaskViewModel
import com.snax1k.chekki.ui.tasks.postponedMessage
import com.snax1k.chekki.ui.tasks.TaskActionsDialog
import com.snax1k.chekki.ui.tasks.TaskUi
import com.snax1k.chekki.ui.theme.AppTheme
import com.snax1k.chekki.ui.theme.ThemePicker
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate

private data class TaskActionsRequest(val task: TaskUi, val tasks: List<TaskUi>)

// Экраны приложения. @Serializable нужен, чтобы стек экранов сохранялся при повороте и после
// выгрузки приложения из памяти.

@Serializable
data object MainRoute : NavKey

/** Список задач группы. */
@Serializable
data class GroupRoute(val group: TaskGroup) : NavKey

/** Карточка задачи. */
@Serializable
data class TaskRoute(val taskId: Long) : NavKey

/** Все привычки: порядок, архив. */
@Serializable
data object HabitsRoute : NavKey

/** Перенос из старого ежедневника. */
@Serializable
data object ImportRoute : NavKey

/** Поиск задач с фильтрами. */
@Serializable
data object SearchRoute : NavKey

/** Календарь: сетка месяца и задачи выбранного дня. */
@Serializable
data object CalendarRoute : NavKey

/** Плитки категорий. */
@Serializable
data object CategoriesRoute : NavKey

/** Задачи категории; [categoryId] null — задачи без категории. */
@Serializable
data class CategoryRoute(val categoryId: Long?) : NavKey

/** Уровни важности: порядок, названия и цвета флажков. */
@Serializable
data object PriorityLevelsRoute : NavKey

/** Статистика задач за неделю, месяц или год. */
@Serializable
data object StatsRoute : NavKey

/** Корень приложения: стек экранов (Navigation 3) и переходы между ними. */
@Composable
fun ChekkiApp(theme: AppTheme, onThemeChange: (AppTheme) -> Unit) {
    val container = (LocalContext.current.applicationContext as ChekkiApplication).container
    val backStack = rememberNavBackStack(MainRoute)
    // Панель новой задачи открывается поверх любого экрана. Её ViewModel живёт, пока открыто
    // приложение, поэтому черновик сохраняется между открытиями.
    var isAddTaskOpen by rememberSaveable { mutableStateOf(false) }
    val addTaskViewModel = viewModel {
        AddTaskViewModel(container.taskRepository, container.currentDate, container.reminderAccess)
    }
    // Панель привычки: какую привычку меняем (NEW_HABIT — новая), null — панель закрыта
    var habitSheetFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val habitEditorViewModel = viewModel { HabitEditorViewModel(container.habitRepository, container.reminderAccess) }
    val openHabitSheet: (Long?) -> Unit = { habitId ->
        if (habitId == null) habitEditorViewModel.startNew() else habitEditorViewModel.startEdit(habitId)
        habitSheetFor = habitId ?: NEW_HABIT
    }
    // Меню ☰ главного экрана
    var isMenuOpen by rememberSaveable { mutableStateOf(false) }
    var isThemePickerOpen by rememberSaveable { mutableStateOf(false) }
    var isTaskReminderSettingsOpen by rememberSaveable { mutableStateOf(false) }
    // Панель категории: какую категорию меняем (NEW_CATEGORY — новая), null — панель закрыта
    var categorySheetFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val categoryEditorViewModel = viewModel { CategoryEditorViewModel(container.taskRepository) }
    val openCategorySheet: (Long?) -> Unit = { categoryId ->
        if (categoryId == null) categoryEditorViewModel.startNew() else categoryEditorViewModel.startEdit(categoryId)
        categorySheetFor = categoryId ?: NEW_CATEGORY
    }
    LaunchedEffect(categorySheetFor) {
        categorySheetFor?.let { categoryEditorViewModel.restoreIfNeeded(it.takeIf { id -> id != NEW_CATEGORY }) }
    }
    // Карточка привычки по долгому нажатию на круг или из «Всех привычек»; null — закрыта
    var habitCardFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val habitCardViewModel = viewModel { HabitCardViewModel(container.habitRepository, container.currentDate) }
    // После выгрузки из памяти открытая панель или карточка вспоминаются, а их ViewModel — нет
    LaunchedEffect(habitSheetFor) {
        habitSheetFor?.let { habitEditorViewModel.restoreIfNeeded(it.takeIf { id -> id != NEW_HABIT }) }
    }
    LaunchedEffect(habitCardFor) {
        habitCardFor?.let(habitCardViewModel::restoreIfNeeded)
    }
    val openHabitCard: (Long) -> Unit = { habitId ->
        habitCardViewModel.open(habitId)
        habitCardFor = habitId
    }

    // Плашка «Задача удалена · Отменить» и «Задача отложена на … · Отменить» внизу, поверх любого экрана
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val deletedMessage = stringResource(R.string.task_deleted)
    val undoLabel = stringResource(R.string.action_undo)
    val showUndo: (message: String, undo: suspend () -> Unit) -> Unit = { message, undo ->
        scope.launch {
            // Новая плашка заменяет прежнюю: прошлое действие уже не отменить
            snackbarHostState.currentSnackbarData?.dismiss()
            // Short — 4 секунды, как в макете; с TalkBack Material держит плашку дольше
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) {
                // Отменяем в фоне приложения: экран могут закрыть раньше, чем база ответит
                container.applicationScope.launch { undo() }
            }
        }
    }
    val showUndoDelete: (DeletedTask) -> Unit = { deleted ->
        showUndo(deletedMessage) { container.taskRepository.restoreTask(deleted) }
    }
    val habitDeletedMessage = stringResource(R.string.habit_deleted)
    val showUndoHabitDelete: (DeletedHabit) -> Unit = { deleted ->
        showUndo(habitDeletedMessage) { container.habitRepository.restoreHabit(deleted) }
    }
    val categoryDeletedMessage = stringResource(R.string.category_deleted)
    val showUndoCategoryDelete: (DeletedCategory) -> Unit = { deleted ->
        showUndo(categoryDeletedMessage) { container.taskRepository.restoreCategory(deleted) }
    }
    val priorityLevelDeletedMessage = stringResource(R.string.priority_level_deleted)
    val showUndoPriorityLevelDelete: (DeletedPriorityLevel) -> Unit = { deleted ->
        showUndo(priorityLevelDeletedMessage) { container.taskRepository.restorePriorityLevel(deleted) }
    }
    val attachmentDeletedMessage = stringResource(R.string.attachments_deleted)
    val showUndoAttachmentDelete: (AttachmentEntity) -> Unit = { deleted ->
        showUndo(attachmentDeletedMessage) { container.taskRepository.restoreAttachment(deleted) }
    }
    val showUndoPostpone: (MovedTask) -> Unit = { moved ->
        val newDate = moved.newDate ?: LocalDate.now()
        val earlier = moved.previousDate != null && moved.newDate != null && moved.newDate < moved.previousDate
        showUndo(postponedMessage(context, newDate, LocalDate.now(), earlier)) {
            container.taskRepository.undoTaskMove(moved)
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    var taskActions by remember { mutableStateOf<TaskActionsRequest?>(null) }
    val openTaskActions: (TaskUi, List<TaskUi>) -> Unit = { task, tasks ->
        keyboard?.hide()
        taskActions = TaskActionsRequest(task, tasks.distinctBy { it.id })
    }

    Box(Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            // Сохранение состояния экранов и своя ViewModel у каждого экрана в стеке:
            // когда экран закрывают, его ViewModel удаляется
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            // Новый экран въезжает справа, назад — уезжает вправо
            transitionSpec = { slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 4 } },
            popTransitionSpec = { slideInHorizontally { -it / 4 } togetherWith slideOutHorizontally { it } },
            predictivePopTransitionSpec = { slideInHorizontally { -it / 4 } togetherWith slideOutHorizontally { it } },
            entryProvider = entryProvider {
                entry<MainRoute> {
                    val viewModel = viewModel {
                        MainViewModel(container.taskRepository, container.habitRepository, container.currentDate)
                    }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    val updateState by container.updateManager.state.collectAsStateWithLifecycle()
                    MainScreen(
                        state = state,
                        onTaskActions = openTaskActions,
                        onTrackerClick = { tracker -> viewModel.checkHabit(tracker.habitId) },
                        onTrackerLongClick = { tracker -> openHabitCard(tracker.habitId) },
                        onAddHabitClick = { openHabitSheet(null) },
                        onMenuClick = { isMenuOpen = true },
                        onStatisticsClick = { backStack.add(StatsRoute) },
                        onQuickEntryClick = { entry ->
                            when (entry) {
                                QuickEntry.Categories -> backStack.add(CategoriesRoute)
                                QuickEntry.Calendar -> backStack.add(CalendarRoute)
                                QuickEntry.Search -> backStack.add(SearchRoute)
                            }
                        },
                        onGroupClick = { group -> backStack.add(GroupRoute(group)) },
                        onAddClick = { isAddTaskOpen = true },
                        banner = {
                            UpdateBanner(
                                state = updateState,
                                onUpdate = container.updateManager::start,
                                onLater = container.updateManager::dismiss,
                                onOpenPermission = {
                                    context.startActivity(container.updateManager.installPermissionIntent())
                                },
                                onDismissUpdated = container.updateManager::dismissUpdated
                            )
                        }
                    )
                }
                entry<GroupRoute> { route ->
                    val viewModel = viewModel {
                        GroupViewModel(route.group, container.taskRepository, container.currentDate)
                    }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    GroupScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onToggleDone = { task -> viewModel.toggleDone(task.id) },
                        onTaskClick = { task -> backStack.add(TaskRoute(task.id)) },
                        onPostpone = { task, date -> viewModel.postpone(task.id, date, showUndoPostpone) },
                        onDelete = { task -> viewModel.delete(task.id, showUndoDelete) },
                        onTaskActions = openTaskActions,
                        onShowMore = viewModel::showMore,
                        onAddClick = { isAddTaskOpen = true }
                    )
                }
                entry<TaskRoute> { route ->
                    val viewModel = viewModel {
                        TaskViewModel(
                            route.taskId,
                            container.taskRepository,
                            container.currentDate,
                            container.reminderAccess,
                            container.attachmentStore
                        )
                    }
                    TaskScreen(
                        viewModel = viewModel,
                        onBack = { backStack.removeLastOrNull() },
                        onDeleted = { deleted ->
                            backStack.removeLastOrNull()
                            showUndoDelete(deleted)
                        },
                        // Отложенная задача уходит из группы, поэтому карточка закрывается, как при удалении
                        onPostponed = { moved ->
                            backStack.removeLastOrNull()
                            showUndoPostpone(moved)
                        },
                        onAttachmentDeleted = showUndoAttachmentDelete
                    )
                }
                entry<ImportRoute> {
                    val viewModel = viewModel {
                        ImportViewModel(
                            importer = container.oldAppImporter,
                            history = container.importHistory,
                            openStream = { uri -> context.contentResolver.openInputStream(uri) },
                            workDir = context.cacheDir
                        )
                    }
                    val step by viewModel.step.collectAsStateWithLifecycle()
                    ImportScreen(
                        step = step,
                        onBack = { backStack.removeLastOrNull() },
                        onFilePicked = viewModel::onFilePicked,
                        onImport = viewModel::import,
                        onReset = viewModel::reset
                    )
                }
                entry<SearchRoute> {
                    val viewModel = viewModel {
                        SearchViewModel(container.taskRepository, container.currentDate, container.recentSearches)
                    }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    SearchScreen(
                        state = state,
                        query = viewModel.query,
                        onQueryChange = viewModel::onQueryChange,
                        onFiltersChange = viewModel::onFiltersChange,
                        onSearch = viewModel::rememberQuery,
                        onRecentClick = viewModel::pickRecent,
                        onRecentRemove = viewModel::removeRecent,
                        onRecentClear = viewModel::clearRecent,
                        onBack = { backStack.removeLastOrNull() },
                        onToggleDone = { task -> viewModel.toggleDone(task.id) },
                        onTaskClick = { task ->
                            viewModel.rememberQuery()
                            backStack.add(TaskRoute(task.id))
                        },
                        onPostpone = { task, date -> viewModel.postpone(task.id, date, showUndoPostpone) },
                        onDelete = { task -> viewModel.delete(task.id, showUndoDelete) },
                        onTaskActions = openTaskActions,
                        onShowMore = viewModel::showMore
                    )
                }
                entry<CalendarRoute> {
                    val viewModel = viewModel { CalendarViewModel(container.taskRepository, container.currentDate) }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    CalendarScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onShowMonth = viewModel::showMonth,
                        onSelectDate = viewModel::selectDate,
                        onToday = viewModel::goToday,
                        onToggleDone = { task -> viewModel.toggleDone(task.id) },
                        onTaskClick = { task -> backStack.add(TaskRoute(task.id)) },
                        onPostpone = { task, date -> viewModel.postpone(task.id, date, showUndoPostpone) },
                        onDelete = { task -> viewModel.delete(task.id, showUndoDelete) },
                        onTaskActions = openTaskActions,
                        onAddClick = {
                            // Новая задача сразу на выбранный день
                            addTaskViewModel.onDatePick(state.selectedDate)
                            isAddTaskOpen = true
                        }
                    )
                }
                entry<CategoriesRoute> {
                    val viewModel = viewModel { CategoriesViewModel(container.taskRepository, container.currentDate) }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    CategoriesScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onCategoryClick = { categoryId -> backStack.add(CategoryRoute(categoryId)) },
                        onCategoryLongClick = { categoryId -> openCategorySheet(categoryId) },
                        onAddCategory = { openCategorySheet(null) },
                        onReorder = viewModel::reorder,
                        onUncategorizedClick = { backStack.add(CategoryRoute(null)) }
                    )
                }
                entry<CategoryRoute> { route ->
                    val viewModel = viewModel {
                        CategoryTasksViewModel(route.categoryId, container.taskRepository, container.currentDate)
                    }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    // Категорию удалили, пока экран был открыт
                    LaunchedEffect(state.isCategoryMissing) {
                        if (state.isCategoryMissing) backStack.remove(route)
                    }
                    CategoryTasksScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onToggleDone = { task -> viewModel.toggleDone(task.id) },
                        onTaskClick = { task -> backStack.add(TaskRoute(task.id)) },
                        onPostpone = { task, date -> viewModel.postpone(task.id, date, showUndoPostpone) },
                        onDelete = { task -> viewModel.delete(task.id, showUndoDelete) },
                        onTaskActions = openTaskActions,
                        onEditCategory = { route.categoryId?.let(openCategorySheet) },
                        onAddClick = {
                            // Новая задача с этого экрана сразу в этой категории
                            addTaskViewModel.onCategorySelect(route.categoryId)
                            isAddTaskOpen = true
                        }
                    )
                }
                entry<StatsRoute> {
                    val viewModel = viewModel { StatsViewModel(container.taskRepository, container.currentDate) }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    StatsScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onSelectPeriod = viewModel::selectPeriod,
                        onPrevious = viewModel::previous,
                        onNext = viewModel::next
                    )
                }
                entry<PriorityLevelsRoute> {
                    val viewModel = viewModel { PriorityLevelsViewModel(container.taskRepository) }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    val suggestedColor = suggestedPriorityColorCode(state.levels)
                    val codes = state.levels.associate { it.id to priorityColorCode(it.color) }
                    PriorityLevelsScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onLevelClick = { level -> viewModel.startEdit(level, codes[level.id] ?: level.color) },
                        onAdd = { viewModel.startNew(suggestedColor) },
                        onReorder = viewModel::reorder
                    )
                    PriorityLevelSheet(viewModel, onDeleted = showUndoPriorityLevelDelete)
                }
                entry<HabitsRoute> {
                    val viewModel = viewModel { HabitsViewModel(container.habitRepository, container.currentDate) }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    HabitsScreen(
                        state = state,
                        onBack = { backStack.removeLastOrNull() },
                        onHabitClick = openHabitCard,
                        onEdit = { habitId -> openHabitSheet(habitId) },
                        onArchive = viewModel::setArchived,
                        onPause = viewModel::pause,
                        onResume = viewModel::resume,
                        onDelete = { habitId -> viewModel.delete(habitId, showUndoHabitDelete) },
                        onReorder = viewModel::reorder,
                        onAdd = { openHabitSheet(null) }
                    )
                }
            }
        )
        SnackbarHost(
            hostState = snackbarHostState,
            // Над плавающими кнопками: они не сдвигаются, и после исчезновения плашки под пальцем не окажется «+»
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = AboveFloatingButtons)
        )
    }

    taskActions?.let { request ->
        val repository = container.taskRepository
        val today by container.currentDate.collectAsStateWithLifecycle(initialValue = LocalDate.now())
        val copiedMessage = stringResource(R.string.task_actions_copied)
        val resources = LocalResources.current
        val id = request.task.id
        TaskActionsDialog(
            task = request.task,
            tasks = request.tasks,
            today = today,
            onDismiss = { taskActions = null },
            onMove = { date ->
                taskActions = null
                scope.launch { repository.moveTask(id, date)?.let(showUndoPostpone) }
            },
            onTime = { time ->
                taskActions = null
                scope.launch { repository.changeTaskTime(id, time) }
            },
            onCopy = {
                scope.launch {
                    val copyId = repository.copyTask(id) ?: return@launch
                    showUndo(copiedMessage) { repository.deleteTask(copyId) }
                }
            },
            onShare = {
                scope.launch {
                    val task = repository.getTaskWithDetails(id)?.task ?: return@launch
                    val subtasks = repository.getSubtasks(id)
                    val text = buildString {
                        append(task.title)
                        if (task.note.isNotBlank()) appendLine().append(task.note)
                        for (subtask in subtasks) appendLine().append("• ").append(subtask.title)
                    }
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, null))
                }
            },
            onDelete = { ids, withRepeatSeries ->
                taskActions = null
                scope.launch {
                    val deleted = repository.deleteTasks(ids, withRepeatSeries)
                    if (deleted.size == 1) showUndoDelete(deleted.single())
                    if (deleted.size > 1) {
                        showUndo(resources.getString(R.string.task_actions_deleted_multiple, deleted.size)) {
                            repository.restoreTasks(deleted)
                        }
                    }
                }
            }
        )
    }
    if (isAddTaskOpen) {
        AddTaskSheet(viewModel = addTaskViewModel, onDismiss = { isAddTaskOpen = false })
    }
    if (habitCardFor != null) {
        HabitCardSheet(
            viewModel = habitCardViewModel,
            onDismiss = { habitCardFor = null },
            onEdit = { habitId ->
                habitCardFor = null
                openHabitSheet(habitId)
            },
            // Карточку открыли из «Всех привычек» — просто возвращаемся к списку
            onShowAll = {
                habitCardFor = null
                if (backStack.lastOrNull() != HabitsRoute) backStack.add(HabitsRoute)
            }
        )
    }
    if (isMenuOpen) {
        val updateManager = container.updateManager
        val latestUpdate by updateManager.latest.collectAsStateWithLifecycle()
        val manualCheck by updateManager.manualCheck.collectAsStateWithLifecycle()
        val seasonalState by container.seasonalIcon.state.collectAsStateWithLifecycle()
        MainMenuSheet(
            onDismiss = {
                isMenuOpen = false
                updateManager.clearManualCheck()
            },
            onHabits = { backStack.add(HabitsRoute) },
            onImport = { backStack.add(ImportRoute) },
            onPriorityLevels = { backStack.add(PriorityLevelsRoute) },
            onTheme = { isThemePickerOpen = true },
            onTaskReminders = { isTaskReminderSettingsOpen = true },
            update = UpdateMenuState(updateManager.installedVersionName, manualCheck, latestUpdate?.versionName),
            onCheckUpdates = updateManager::checkNow,
            onShowUpdate = updateManager::showLatest,
            seasonal = seasonalState,
            onSeasonalToggle = { enabled -> container.seasonalIcon.setEnabled(enabled) }
        )
    }
    if (isThemePickerOpen) {
        ThemePicker(theme, onThemeChange, onDismiss = { isThemePickerOpen = false })
    }
    if (isTaskReminderSettingsOpen) {
        TaskReminderSettings(container.reminderAccess, onDismiss = { isTaskReminderSettingsOpen = false })
    }
    if (categorySheetFor != null) {
        CategorySheet(
            viewModel = categoryEditorViewModel,
            onDismiss = { categorySheetFor = null },
            onDeleted = showUndoCategoryDelete
        )
    }
    if (habitSheetFor != null) {
        HabitSheet(
            viewModel = habitEditorViewModel,
            onDismiss = { habitSheetFor = null },
            onDeleted = showUndoHabitDelete
        )
    }
}

/** Значение [habitSheetFor] для новой привычки: у настоящих привычек id положительные. */
private const val NEW_HABIT = -1L

/** Значение [categorySheetFor] для новой категории. */
private const val NEW_CATEGORY = -1L
