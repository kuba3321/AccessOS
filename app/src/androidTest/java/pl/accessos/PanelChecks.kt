package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/** Exercises the view hierarchy on the isolated AVD. Window routing is a separate system test. */
internal object PanelChecks {
    fun run(test: Instrumentation) {
        val ctx = test.targetContext
        val host = test.startActivitySync(Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            var failure: Throwable? = null
            test.runOnMainSync {
                runCatching {
                    val frame = FrameLayout(host)
                    var touches = 0
                    frame.addView(View(host).apply {
                        setOnTouchListener { _, event ->
                            if (event.actionMasked == MotionEvent.ACTION_DOWN) touches++
                            true
                        }
                    })
                    host.setContentView(frame)
                    fun layout() {
                        val width = host.ice(320)
                        val height = host.ice(560)
                        frame.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                        frame.layout(0, 0, width, height)
                    }
                    fun tap(x: Float, y: Float, time: Long = SystemClock.uptimeMillis()) {
                        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                            val event = MotionEvent.obtain(time, time, action, x, y, 0)
                            try { frame.dispatchTouchEvent(event) } finally { event.recycle() }
                        }
                    }
                    layout()
                    val middle = frame.width / 2f
                    val centre = frame.height / 2f
                    tap(middle, centre)
                    check(touches == 1) { "Background counter inactive" }
                    touches = 0
                    for (state in listOf("Mikrofon wyłączony", "Słucham", "Szukam")) {
                        for (point in listOf(middle to centre, 4f to centre)) {
                            var stops = 0
                            var starts = 0
                            val panel = LivePanel(host, { stops++ }, {})
                            panel.render(state, state == "Szukam")
                            if (state == "Mikrofon wyłączony") panel.confirmStart { starts++ }
                            frame.addView(panel)
                            layout()
                            val controls = arrayListOf<View>()
                            panel.findViewsWithText(controls, "Stop. Zatrzymaj", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                            val stop = controls.first { it.isShown }
                            check(stop.width >= host.ice(48) && stop.height >= host.ice(48))
                            tap(point.first, point.second)
                            check(touches == 0) { "Touch reached the background ($state)" }
                            check(stops == 1 && starts == 0) { "STOP failed ($state)" }
                            check(!stop.performClick()) { "Old STOP accepted a second action" }
                            frame.removeView(panel)
                        }
                    }

                    // A gesture begun before the new Mów button was armed cannot
                    // start recording or fall through to the surrounding STOP.
                    val problems = mutableListOf<String>()
                    var starts = 0
                    var stops = 0
                    val oldTap = SystemClock.uptimeMillis()
                    val confirmation = LivePanel(host, { stops++ }, {})
                    confirmation.confirmStart { starts++ }
                    frame.addView(confirmation)
                    layout()
                    val matches = arrayListOf<View>()
                    confirmation.findViewsWithText(matches, "Mów", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                    val talk = matches.single { it.isShown }
                    check(talk.width >= host.ice(48) && talk.height >= host.ice(48))
                    val hit = Rect(0, 0, talk.width, talk.height)
                    frame.offsetDescendantRectToMyCoords(talk, hit)
                    tap(hit.exactCenterX(), hit.exactCenterY(), oldTap)
                    if (starts != 0 || stops != 0 || touches != 0 || !talk.isShown)
                        problems += "Trailing tap changed the confirmation panel"
                    frame.removeView(confirmation)

                    val home = HomeView(host)
                    frame.addView(home)
                    home.render(Screen())
                    layout()
                    fun offlineVisible(): Boolean {
                        val actions = arrayListOf<View>()
                        home.findViewsWithText(actions, host.getString(R.string.mila_local_action),
                            View.FIND_VIEWS_WITH_TEXT)
                        return actions.any { it.isShown }
                    }
                    fun openSettings() {
                        val icons = arrayListOf<View>()
                        home.findViewsWithText(icons, "Ustawienia AccessOS", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                        check(icons.single { it.isShown }.performClick())
                    }
                    check(!MilaVault.configured(ctx) && !offlineVisible())
                    openSettings()
                    try {
                        MilaVault.save(ctx, MilaProfile("https://mila-test.run.app", "A".repeat(43), false))
                        home.refreshSetup()
                        check(home.back())
                        if (!offlineVisible()) problems += "Offline option absent after saving profile"
                        openSettings()
                    } finally {
                        MilaVault.clear(ctx)
                    }
                    home.refreshSetup()
                    check(home.back())
                    if (offlineVisible()) problems += "Stale profile after removal"
                    check(problems.isEmpty()) { problems.joinToString() }
                }.onFailure { failure = it }
            }
            failure?.let { throw it }
        } finally {
            test.runOnMainSync { host.finish() }
        }
    }
}
