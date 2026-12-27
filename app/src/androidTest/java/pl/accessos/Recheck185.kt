package pl.accessos

import android.app.Instrumentation
import android.os.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Offline production window capture under repeated guard reads. No speech,
 * network, user account, dispatch or interaction with the pinned fixture. */
internal class Recheck185(private val host:Instrumentation,private val nav:NavService,private val result:Bundle) {
    fun run(v:View60,app:Grant61,ready:()->Boolean) {
        val qa=OfflineOwnerFixture(nav)
        val demo=qa.profile(owner=true,scribe=false)
        qa.checkUnpaired()
        check(BuildConfig.BUILD_TYPE=="mobileQa" && !MilaEndpoint.provisionable &&
            v.pkg==ExternalApp109.HOURS.pkg && app.pkg==v.pkg && !app.network &&
            app.signer==ExternalApp109.HOURS.signer && nav.run60==null && !Registry61.anyMic(nav))
        val handler=Handler(Looper.getMainLooper())
        val tag=Any()
        var controller:Control60?=null
        var token:Task50?=null
        var vision:Vision60?=null
        var scans=0
        var longest=0L
        try {
            MilaVault.save(nav,demo)
            val owner=checkNotNull(MilaVault.read(nav))
            val g=app.copy(mode=Access61.NAV,autoTabs=true)
            val grants=mapOf(g.alias to g)
            host.runOnMainSync {
                check(ready() && OwnerConsent106.current(nav,owner))
                Apps60.set(nav,true)
                check(Owner106.change(nav,owner,app,g.mode,autoTabs=true,
                    scopes=setOf(Owner106.Scope.BROWSE,Owner106.Scope.HYBRID149)))
                val task=checkNotNull(Owner106.task(nav,owner,"Odczytaj widok."))
                token=task
                val scope=Scope61.parse(g.alias,task,grants)
                // Never start the controller. Its identity pins ImageGate104.
                controller=Control60(nav,task,owner,g.alias,scope,false,null,null,client={ error("offline") }) {}
                nav.run60=controller
                fun active()=nav.run60===controller && ready() && !Handoff91.blocked &&
                    !Registry61.anyMic(nav) && Owner106.currentScope(nav,owner,task,grants)
                val tree=Hands60(nav,permitted={false},browse106=true,window162={
                    active() && Owner106.hybrid(nav,owner,g)
                }) { nav.revision60 }
                fun observe():View60? {
                    val at=SystemClock.uptimeMillis()
                    val value=if(active())tree.observe(v.pkg) else null
                    longest=maxOf(longest,SystemClock.uptimeMillis()-at)
                    scans++
                    return value?.takeIf { !tree.handoffRequired && it==v && Privacy91.windowAllowed(v.pkg,it) }
                }
                check(observe()==v)
                vision=Vision60(nav,imageAllowed={access,grant,view->
                    access==Access96.OWNER && grant==g && view==v && active() && Owner106.hybrid(nav,owner,g)
                },observeHybrid170={ observe() },qaFailure={result.putString("failure185",it.name)})
                fun guard() {
                    if(observe()==null)result.putString("changed185","yes")
                    else handler.postDelayed(::guard,tag,AudioWatch137.PERIOD)
                }
                guard()
            }
            repeat(2) { i ->
                val accepted=CompletableFuture<Boolean>()
                val start=SystemClock.uptimeMillis()
                host.runOnMainSync {
                    checkNotNull(vision).capture(v,{ ready() && nav.run60===controller },
                        hybrid149={ready()}) { photo ->
                        photo?.jpeg?.fill(0)
                        accepted.complete(photo!=null)
                    }
                }
                val success=accepted.get(18,TimeUnit.SECONDS)
                result.putString("pair185_"+i,"ok=$success time="+(SystemClock.uptimeMillis()-start)+
                    " scans=$scans max=$longest")
                check(success && !result.containsKey("changed185"))
                SystemClock.sleep(450)
            }
        } finally {
            host.runOnMainSync {
                handler.removeCallbacksAndMessages(tag)
                vision?.cancelLocal106()
                if(nav.run60===controller)nav.run60=null
                token?.let { Owner106.finish(it); it.stopResults() }
            }
            MilaVault.clear(nav)
            check(qa.emptyVault() && !Registry61.anyMic(nav))
            result.putString("cleared185","yes")
        }
    }
}
