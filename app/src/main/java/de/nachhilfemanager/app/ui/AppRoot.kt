package de.nachhilfemanager.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.settings.AppSettings
import de.nachhilfemanager.app.ui.components.AppBackdrop
import de.nachhilfemanager.app.ui.components.LocalHapticsEnabled
import de.nachhilfemanager.app.ui.navigation.CalendarRoute
import de.nachhilfemanager.app.ui.navigation.CourseLessonsRoute
import de.nachhilfemanager.app.ui.navigation.GlassBottomBar
import de.nachhilfemanager.app.ui.navigation.HomeRoute
import de.nachhilfemanager.app.ui.navigation.LessonRoute
import de.nachhilfemanager.app.ui.navigation.ManageCoursesRoute
import de.nachhilfemanager.app.ui.navigation.MaterialsRoute
import de.nachhilfemanager.app.ui.navigation.ReaderRoute
import de.nachhilfemanager.app.ui.navigation.SettingsRoute
import de.nachhilfemanager.app.ui.navigation.StorageRoute
import de.nachhilfemanager.app.ui.navigation.SubjectDetailRoute
import de.nachhilfemanager.app.ui.navigation.SubjectsRoute
import de.nachhilfemanager.app.ui.navigation.Tab
import de.nachhilfemanager.app.ui.reader.ReaderScreen
import de.nachhilfemanager.app.ui.screens.calendar.CalendarScreen
import de.nachhilfemanager.app.ui.screens.courses.CourseEditorSheet
import de.nachhilfemanager.app.ui.screens.courses.ManageCoursesScreen
import de.nachhilfemanager.app.ui.screens.home.HomeScreen
import de.nachhilfemanager.app.ui.screens.importer.ImportSheet
import de.nachhilfemanager.app.ui.screens.lessons.CourseLessonsScreen
import de.nachhilfemanager.app.ui.screens.lessons.LessonScreen
import de.nachhilfemanager.app.ui.screens.lessons.NewLessonRequest
import de.nachhilfemanager.app.ui.screens.lessons.QuickLessonSheet
import de.nachhilfemanager.app.ui.screens.materials.MaterialsScreen
import de.nachhilfemanager.app.ui.screens.settings.SettingsScreen
import de.nachhilfemanager.app.ui.screens.settings.StorageScreen
import de.nachhilfemanager.app.ui.screens.subjects.SubjectDetailScreen
import de.nachhilfemanager.app.ui.screens.subjects.SubjectEditorSheet
import de.nachhilfemanager.app.ui.screens.subjects.SubjectsScreen
import de.nachhilfemanager.app.ui.theme.CompactAppType
import de.nachhilfemanager.app.ui.theme.DefaultAppType
import de.nachhilfemanager.app.ui.theme.LocalAppType
import de.nachhilfemanager.app.ui.theme.LocalHazeState
import de.nachhilfemanager.app.ui.theme.NachhilfeTheme
import de.nachhilfemanager.app.ui.util.widthClassOf
import de.nachhilfemanager.app.ui.util.WidthClass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.time.LocalDate

private data class ImportTarget(val courseId: Long?, val lessonId: Long?)

private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

/** Navigation muss auf dem Main-Thread laufen – auch wenn sie aus einer Coroutine heraus ausgelöst wird. */
private fun onMain(block: () -> Unit) {
    if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else mainHandler.post(block)
}

@Composable
fun AppRoot(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val currentCourse by vm.currentCourse.collectAsStateWithLifecycle()
    val s = settings ?: AppSettings()
    NachhilfeTheme(
        themeMode = s.themeMode,
        glassLevel = s.glassLevel,
        accent = currentCourse?.let { Color(it.colorArgb) },
    ) {
        CompositionLocalProvider(LocalHapticsEnabled provides s.hapticsEnabled) {
            AppContent(vm, s, currentCourse)
        }
    }
}

@Composable
private fun AppContent(vm: MainViewModel, settings: AppSettings, currentCourse: CourseEntity?) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val hazeState = rememberHazeState()
    val toast = remember { ToastState() }

    var lastTab by rememberSaveable { mutableStateOf(Tab.Courses) }
    val currentTab = when {
        dest == null -> lastTab
        dest.hasRoute<HomeRoute>() -> Tab.Courses
        dest.hasRoute<CalendarRoute>() -> Tab.Calendar
        dest.hasRoute<SubjectsRoute>() -> Tab.Subjects
        dest.hasRoute<MaterialsRoute>() -> Tab.Materials
        dest.hasRoute<SettingsRoute>() -> Tab.Settings
        else -> lastTab
    }
    lastTab = currentTab
    val inReader = dest?.hasRoute<ReaderRoute>() == true

    // Overlays
    var courseEditor by remember { mutableStateOf<CourseEntity?>(null) }
    var courseEditorOpen by remember { mutableStateOf(false) }
    var newLesson by remember { mutableStateOf<NewLessonRequest?>(null) }
    var subjectEditorOpen by remember { mutableStateOf(false) }
    var plusMenu by remember { mutableStateOf(false) }
    var importTarget by remember { mutableStateOf<ImportTarget?>(null) }
    val importSession by vm.import.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        val t = importTarget
        if (uris.isNotEmpty()) {
            vm.importUris(uris, t?.courseId, t?.lessonId, autoAssign = t?.courseId != null || t?.lessonId != null)
        }
        importTarget = null
    }

    val actions = remember(nav) {
        object : AppActions {
            override fun openLesson(id: Long) = onMain { nav.navigate(LessonRoute(id)) { launchSingleTop = true } }
            override fun openReader(ids: List<Long>, index: Int) = onMain {
                if (ids.isNotEmpty()) nav.navigate(ReaderRoute.of(ids, index)) { launchSingleTop = true }
            }
            override fun openSubject(id: Long) = onMain { nav.navigate(SubjectDetailRoute(id)) { launchSingleTop = true } }
            override fun openCourseLessons(courseId: Long) = onMain { nav.navigate(CourseLessonsRoute(courseId)) { launchSingleTop = true } }
            override fun openManageCourses() = onMain { nav.navigate(ManageCoursesRoute) { launchSingleTop = true } }
            override fun openStorage() = onMain { nav.navigate(StorageRoute) { launchSingleTop = true } }
            override fun goToTab(tab: Tab) = onMain { navigateTab(nav, tab) }
            override fun back() = onMain { nav.navigateUp() }
            override fun selectCourse(id: Long) = vm.selectCourse(id)
            override fun newCourse() { courseEditor = null; courseEditorOpen = true }
            override fun editCourse(course: CourseEntity) { courseEditor = course; courseEditorOpen = true }
            override fun newLesson(courseId: Long?, date: LocalDate?, startMinute: Int?) {
                newLesson = NewLessonRequest(courseId, date, startMinute)
            }
            override fun newSubject() { subjectEditorOpen = true }
            override fun importPdfs(courseId: Long?, lessonId: Long?) {
                importTarget = ImportTarget(courseId, lessonId)
                picker.launch(arrayOf("application/pdf"))
            }
            override fun toast(message: String, error: Boolean) = toast.show(message, error)
        }
    }

    CompositionLocalProvider(LocalHazeState provides hazeState, LocalAppActions provides actions) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = widthClassOf(maxWidth.value) != WidthClass.Compact
            CompositionLocalProvider(LocalAppType provides if (wide) DefaultAppType else CompactAppType) {
            AppBackdrop(Modifier.fillMaxSize().hazeSource(hazeState, zIndex = 0f))
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (inReader) Modifier else Modifier.hazeSource(hazeState, zIndex = 1f)),
            ) {
                NavHost(
                    navController = nav,
                    startDestination = HomeRoute,
                    enterTransition = { fadeIn(tween(260)) + scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.97f) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(260)) },
                    popExitTransition = { fadeOut(tween(200)) + scaleOut(tween(220), targetScale = 0.97f) },
                ) {
                    composable<HomeRoute> {
                        HomeScreen(currentCourse = currentCourse, ready = vm.ready.collectAsStateWithLifecycle().value)
                    }
                    composable<CalendarRoute> { CalendarScreen(defaultCourseId = null) }
                    composable<SubjectsRoute> { SubjectsScreen() }
                    composable<MaterialsRoute> { MaterialsScreen() }
                    composable<SettingsRoute> { SettingsScreen() }
                    composable<LessonRoute>(
                        enterTransition = { slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { it / 3 } + fadeIn() },
                        popExitTransition = { slideOutHorizontally(tween(250)) { it / 3 } + fadeOut(tween(200)) },
                    ) { entry ->
                        LessonScreen(entry.toRoute<LessonRoute>().id)
                    }
                    composable<SubjectDetailRoute>(
                        enterTransition = { slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { it / 3 } + fadeIn() },
                        popExitTransition = { slideOutHorizontally(tween(250)) { it / 3 } + fadeOut(tween(200)) },
                    ) { entry ->
                        SubjectDetailScreen(entry.toRoute<SubjectDetailRoute>().id)
                    }
                    composable<CourseLessonsRoute>(
                        enterTransition = { slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { it / 3 } + fadeIn() },
                        popExitTransition = { slideOutHorizontally(tween(250)) { it / 3 } + fadeOut(tween(200)) },
                    ) { entry ->
                        CourseLessonsScreen(entry.toRoute<CourseLessonsRoute>().courseId)
                    }
                    composable<ManageCoursesRoute> { ManageCoursesScreen(currentCourseId = currentCourse?.id) }
                    composable<StorageRoute> { StorageScreen() }
                    composable<ReaderRoute>(
                        enterTransition = { fadeIn(tween(220)) + scaleIn(tween(300), initialScale = 0.94f) },
                        exitTransition = { fadeOut(tween(150)) },
                        popExitTransition = { fadeOut(tween(200)) + scaleOut(tween(220), targetScale = 0.96f) },
                    ) { entry ->
                        val r = entry.toRoute<ReaderRoute>()
                        ReaderScreen(r.idList, r.index, stylusOnly = settings.stylusOnlyDrawing)
                    }
                }
            }

            // Plus-Menü (Schnellaktionen)
            QuickActionMenu(
                visible = plusMenu,
                hasCourse = currentCourse != null,
                wide = wide,
                onDismiss = { plusMenu = false },
                onNewLesson = { plusMenu = false; actions.newLesson(currentCourse?.id) },
                onImport = { plusMenu = false; actions.importPdfs(currentCourse?.id, null) },
                onNewCourse = { plusMenu = false; actions.newCourse() },
                onNewSubject = { plusMenu = false; actions.newSubject() },
            )

            val plusRotation by animateFloatAsState(if (plusMenu) 45f else 0f, spring(0.6f, Spring.StiffnessMediumLow), label = "plus")
            AnimatedVisibility(
                visible = !inReader,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(0.8f, Spring.StiffnessMediumLow)) { it * 2 } + fadeIn(),
                exit = slideOutVertically(tween(220)) { it * 2 } + fadeOut(tween(150)),
            ) {
                GlassBottomBar(
                    selected = currentTab,
                    onSelect = { tab ->
                        plusMenu = false
                        navigateTab(nav, tab)
                    },
                    onPlus = { plusMenu = !plusMenu },
                    wide = wide,
                    plusRotation = plusRotation,
                    modifier = Modifier.navigationBarsPadding().padding(bottom = 14.dp),
                )
            }

            ToastHost(toast, Modifier.align(Alignment.TopCenter))
            }
        }

        if (courseEditorOpen) {
            CourseEditorSheet(
                course = courseEditor,
                onDismiss = { courseEditorOpen = false },
                onCreated = { id ->
                    onMain {
                        vm.selectCourse(id)
                        courseEditorOpen = false
                        navigateTab(nav, Tab.Courses)
                        toast.show("Kurs angelegt")
                    }
                },
            )
        }
        newLesson?.let { req ->
            QuickLessonSheet(
                request = req,
                defaultCourseId = currentCourse?.id,
                defaultDuration = settings.defaultDurationMinutes,
                onDismiss = { newLesson = null },
                onCreated = { id ->
                    onMain {
                        newLesson = null
                        nav.navigate(LessonRoute(id)) { launchSingleTop = true }
                    }
                },
            )
        }
        if (subjectEditorOpen) {
            SubjectEditorSheet(subject = null, onDismiss = { subjectEditorOpen = false })
        }
        importSession?.let { session ->
            ImportSheet(
                session = session,
                currentCourseId = currentCourse?.id,
                onAssign = { docs, courseId, lessonId, subjectId ->
                    vm.assignImported(docs, courseId, lessonId, subjectId)
                    toast.show(if (docs.size == 1) "PDF gespeichert" else "${docs.size} PDFs gespeichert")
                },
                onDismiss = { vm.clearImport() },
            )
        }
    }
}

private fun navigateTab(nav: androidx.navigation.NavHostController, tab: Tab) {
    val route: Any = when (tab) {
        Tab.Courses -> HomeRoute
        Tab.Calendar -> CalendarRoute
        Tab.Subjects -> SubjectsRoute
        Tab.Materials -> MaterialsRoute
        Tab.Settings -> SettingsRoute
    }
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

