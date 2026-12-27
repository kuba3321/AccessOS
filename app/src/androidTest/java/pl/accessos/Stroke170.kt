package pl.accessos

import java.util.concurrent.atomic.AtomicBoolean

/** The isolated actor can reject a model proposal. It cannot supply a
 * direction, geometry or confirmation. No image is passed to the test. */
internal class Stroke170(
    private val service:NavService, private val grant:Grant61, private val profile:MilaProfile,
    private val task:Task50, private val events:(List<String>)->List<String>,
    private val broad:Boolean, private val attached:()->Boolean
) {
    private val offer=if(broad)listOf("qaStroke174=eligible","seq=1 image=true op=swipe_left")
        else listOf("seq=1 image=false op=vision","question=ready","seq=2 image=true op=swipe_left")
    private val expected=offer+listOf("question=ready","gesture=ACCEPTED","stroke170=completed","played=true return=true",
        "stopReason=RESULT_PLAYED","stopped")
    private val observed=if(broad)expected+listOf("seq=1 image=false op=vision","dispatch=accepted") else expected
    private val initial=events(observed)
    private val marked=AtomicBoolean()
    @Volatile private var swipe:Move60?=null
    private var seen=false

    fun valid()=BuildConfig.BUILD_TYPE=="mobileQa" && !profile.scribe && !profile.externalVoice &&
        !grant.network && !grant.autoTabs && !Registry61.anyMic(service) && !Handoff91.blocked &&
        grant.pkg==ExternalApp109.TOUCH.pkg && grant.signer==ExternalApp109.TOUCH.signer &&
        NavService.current===service && Owner106.current(service,profile,task) &&
        if(broad)attached() && grant.version==ExternalApp109.TOUCH.version &&
            service.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_DENIED &&
            Broad172.gestures174(service,profile,grant) && Owner106.hybrid(service,profile,grant)
        else Owner106.titledGesture(service,profile,grant)

    // The test may veto an unexpected proposal. It never substitutes its own direction or box.
    fun proposal(seq:Int,v:View60,m:Move60) {
        if(broad) {
            val box=checkNotNull(m.box)
            check(seq==1 && swipe==null && valid() && service.revision60==v.revision &&
                !v.localOcrVeto && v.omitted161.isEmpty() && v.proof173==null &&
                LocalVision104.onlyAppTitle(v,grant.label) && box.top>=v.height/4 &&
                m.op=="swipe_left" && m.id.isEmpty() && m.percent==null && m.track==null && m.chart==null &&
                OwnerSurface133.permits174(grant,v,m) && Visual61.question174(v,m)!=null &&
                !Visual61.restrictedCaption(m.value))
            swipe=m
            // The external QA actor still needs the controller's live question
            // after playback. This marker cannot confirm or dispatch anything.
            android.util.Log.i("MilaAndroid","qaStroke174=eligible")
            return
        }
        check(valid() && OwnerSurface133.eligible(grant,v) && v.items.size==1 && swipe==null)
        if(seq==1)check(m==Move60("vision")) else {
            check(seq==2 && m.op=="swipe_left" && OwnerSurface133.permits(grant,v,m))
            swipe=m
        }
    }

    fun watch(m:Move60,changed:Boolean) {
        if(seen || m!=swipe || !valid())return
        seen=true
        marked.set(changed)
    }

    // Control60 has closed its visit at this point. Only check the saved
    // observation and require playback and normal teardown. No proof of a persistent effect.
    fun verified()=marked.get() && events(observed)==initial+expected
}
