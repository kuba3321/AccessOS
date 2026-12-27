package pl.accessos

import android.app.Activity
import android.app.Dialog
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * One blocking request on the Gmail worker. No Activity or answer is cached in
 * the shared reader. No form, requestState or choice ever enters the planner.
 */
internal object ApprovalPort100 {
    private val bound = ThreadLocal<(WorkspaceApproval100)->Int?>()
    fun ask(form:WorkspaceApproval100):Int? = bound.get()?.invoke(form)

    fun <T> during(host:Activity, local:Voice, current:()->Boolean, cancel:()->Unit, action:()->T):T {
        check(Looper.myLooper()!=Looper.getMainLooper() && bound.get()==null)
        val deadline=SystemClock.elapsedRealtime()+120_000L
        bound.set { request ->
            val selected=choose(host,local,current,cancel,request,deadline)
            if(selected!=null && DailyAccess.currentReader100(host))selected else null
        }
        return try { action() } finally { bound.remove() }
    }

    private fun choose(host:Activity, local:Voice, current:()->Boolean, cancel:()->Unit,
                       form:WorkspaceApproval100, deadline:Long):Int? {
        val remaining=deadline-SystemClock.elapsedRealtime()
        if(remaining<=0)return null
        val open=AtomicBoolean(true)
        val result=AtomicReference<Int?>(null)
        val answered=CountDownLatch(1)
        val main=Handler(Looper.getMainLooper())
        main.post {
            fun live() = open.get() && !host.isFinishing && !host.isDestroyed && host.dailyUnlocked() &&
                Handoff91.blocked && SystemClock.elapsedRealtime()<deadline && current()
            if(!live()){ answered.countDown(); return@post }
            val dialog=Dialog(host)
            val gate=Readback100(form,SystemClock.elapsedRealtime())
            val column=LinearLayout(host).apply { orientation=LinearLayout.VERTICAL }
            val page=ScrollView(host).apply { addView(column) }
            val content=LinearLayout(host).apply { orientation=LinearLayout.VERTICAL }
            fun close(index:Int?=null) {
                if(!open.compareAndSet(true,false))return
                result.set(index)
                // Successful readback keeps the original private audio route.
                if(index==null && current())cancel()
                dialog.dismiss()
                answered.countDown()
            }
            fun button(caption:String, click:()->Unit) = Button(host).apply {
                minHeight=(60*resources.displayMetrics.density).toInt()
                autoLinkMask=0
                linksClickable=false
                text=caption
                isAllCaps=false
                filterTouchesWhenObscured=true
                setOnClickListener { if(isEnabled && isShown && dialog.window?.decorView?.hasWindowFocus()==true)click() }
            }
            val operation=when(form.tool){
                "list_drafts" -> "Odczyt do pięciu niewysłanych szkiców z tematem AccessOS"
                "search_threads" -> "Wyszukanie wątków"
                "get_thread" -> "Odczyt nagłówków wątku"
                "get_message" -> "Odczyt treści wiadomości"
                else -> return@post close()
            }
            val intro="Google Gmail. $operation. Treść pytania Google."
            val text=listOf(intro,form.message,form.title).joinToString(" ")
            column.addView(TextView(host).apply { autoLinkMask=0; linksClickable=false; this.text=text; textSize=19f; isSaveEnabled=false })
            val buttons=form.options.mapIndexed { i, choice ->
                val caption=when(choice.code){
                    "ALLOW_ONCE" -> "Zezwól jeden raz"
                    "DENY_ONCE" -> "Odmów jeden raz"
                    else -> "Szerszy dostęp wyłączony"
                }
                button("$caption. ${choice.label}") {
                    if(choice.allowed && live() && gate.consume(form,SystemClock.elapsedRealtime()))close(i)
                    else close()
                }.apply { isEnabled=false; column.addView(this,-1,-2) }
            }
            content.addView(page,LinearLayout.LayoutParams(-1,0,1f))
            content.addView(button("Stop. Anuluj odczyt"){close()},-1,-2)
            dialog.setContentView(content)
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            dialog.setOnDismissListener { close() }
            runCatching {
                dialog.show()
                dialog.window?.setLayout(-1,-1)
                val notice=text+" Koniec pytania. "+buttons.joinToString(". "){ it.text.toString() }+". Wybierz osobiście lub anuluj."
                sayInfo50(local,notice,::live) { ok ->
                    if(!live() || !gate.played(ok))close()
                    else buttons.forEachIndexed { i,b -> b.isEnabled=form.options[i].allowed }
                }
                fun monitor() {
                    if(!open.get()){if(dialog.isShowing)dialog.dismiss();return}
                    if(!live())close() else main.postDelayed(::monitor,150)
                }
                monitor()
            }.onFailure { close() }
        }
        try {
            if(!answered.await(remaining,TimeUnit.MILLISECONDS))return null
            return result.get()
        } finally { open.set(false) }
    }
}
