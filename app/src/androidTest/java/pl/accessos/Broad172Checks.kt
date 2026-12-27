package pl.accessos

import android.app.Instrumentation
import android.os.Bundle

/** Local consent lifecycle only. No app launch, accessibility service or remote pairing. */
internal object Broad172Checks {
    private fun navigationRevocationRejectsOverlapPendingAndOtherPayloads() {
        fun packet(pending:String?=null,paused:Boolean=false,overlap:Boolean=false)=
            Voice61Turn("Wyłącz szeroki dostęp",pending,paused,overlap).packet("a".repeat(32),1)
        OwnerProtocol106.checkRevoke172(packet())
        OwnerProtocol106.checkRevoke172(packet(paused=true))
        for(bad in listOf(packet("pending"),packet(paused=true,overlap=true),
            packet().apply { getJSONObject("screen").put("image","") },
            packet().apply { getJSONArray("history").put("old") },
            packet().apply { getJSONObject("task").put("seq",0) })) {
            check(runCatching { OwnerProtocol106.checkRevoke172(bad) }.isFailure)
        }
    }

    fun run(host:Instrumentation,report:Bundle) {
        val c=host.targetContext
        fun stage(name:String)=report.putString("broadStage172",name)
        stage("VOICE_WIRE")
        navigationRevocationRejectsOverlapPendingAndOtherPayloads()
        stage("ISOLATION")
        val qa=OfflineOwnerFixture(c)
        qa.requireEmpty()
        fun offline(app:ExternalApp109):Grant61 {
            val g=checkNotNull(Grant61.inspect(c,app.pkg,Access61.READ))
            check(!g.network && g.signer==app.signer && g.version==app.version)
            return g
        }
        stage("FIXTURES")
        val manual=offline(ExternalApp109.TOUCH)
        val selected=offline(ExternalApp109.PERIOD)
        val excluded=offline(ExternalApp109.DEFENCE)
        val nav=selected.copy(mode=Access61.NAV)
        fun saved()=checkNotNull(MilaVault.read(c)).also {
            check(OwnerConsent106.current(c,it) && !it.scribe && !it.externalVoice &&
                !Registry61.anyMic(c) && qa.isolated())
        }
        val unbound=qa.profile(owner=true,scribe=false)
        stage("OWNER")
        qa.requireEmpty()
        try {
            MilaVault.save(c,unbound)
            val owner=saved()
            Apps60.set(c,true)
            stage("MANUAL")
            check(Owner106.change(c,owner,manual,Access61.READ))
            val original=checkNotNull(Owner106.saved(c,manual))
            fun manualUnchanged(p:MilaProfile) {
                check(original.scopes.isEmpty() && Owner106.saved(c,manual)==original &&
                    Registry61.current(c,manual) && !Broad172.active(c,p,manual))
                check(Apps60.legacyGrants(c,Access96.DEV).isEmpty())
            }
            manualUnchanged(owner)
            check(!Broad172.enabled(c,owner))

            stage("PREVIEW")
            val shown=checkNotNull(Broad172.preview(c,owner))
            val candidates=(shown.available+shown.excluded).map { it.pkg }.toSet()
            check(!shown.enabled && !shown.future && manual.pkg !in candidates)
            check(shown.available.any { it.pkg==selected.pkg } && shown.available.any { it.pkg==excluded.pkg })
            val omit=candidates-selected.pkg
            check(!Broad172.save(c,unbound,shown,false,omit) && !Broad172.enabled(c,owner))
            stage("SAVE")
            check(qa.isolated() && Broad172.save(c,owner,shown,false,omit))
            val live=saved()
            check(Broad172.enabled(c,live))
            val active=checkNotNull(Broad172.preview(c,live))
            check(active.enabled && !active.future && active.available.single().pkg==selected.pkg &&
                active.excluded.map { it.pkg }.toSet()==omit)
            stage("SCOPE")
            manualUnchanged(live)
            check(Registry61.ownerInventory158(c,live).toSet()==setOf(manual,nav))
            check(Registry61.current(c,nav) && Broad172.active(c,live,nav))
            val permit=checkNotNull(Owner106.saved(c,nav))
            check(permit.allows(Owner106.Scope.HYBRID149,false) &&
                !permit.allows(Owner106.Scope.VOICE_IMAGE168,false))
            check(!Broad172.active(c,unbound,nav) &&
                !Broad172.active(c,live,nav.copy(version=nav.version+1)))
            check(!Broad172.active(c,live,excluded) &&
                !Broad172.active(c,live,excluded.copy(mode=Access61.NAV)))

            stage("FUTURE")
            check(Broad172.save(c,live,active,true,omit))
            val future=checkNotNull(Broad172.preview(c,live))
            check(future.future && future.enabled && !Broad172.save(c,live,active,true,omit))
            Broad172.refresh(c,live)
            check(Broad172.active(c,live,nav) && !Broad172.active(c,live,excluded.copy(mode=Access61.NAV)))
            val storage=Registry61.prefs(c)
            val history=checkNotNull(storage.getStringSet("wide.known.172",null)).toSet()
            check(history.isNotEmpty())
            check(Broad172.save(c,live,future,false,omit))
            check(storage.getStringSet("wide.known.172",null)?.containsAll(history)==true)
            manualUnchanged(live)
            stage("REVOKE")
            check(Broad172.revoke(c,live))
            fun revoked(p:MilaProfile) {
                manualUnchanged(p)
                check(!Broad172.enabled(c,p) && !Broad172.active(c,p,nav))
                check(!Registry61.current(c,nav) && Owner106.saved(c,nav)==null &&
                    Registry61.ownerInventory158(c,p)==listOf(manual))
            }
            revoked(live)
            stage("STALE_PREVIEW")
            check(qa.isolated() && !Broad172.save(c,live,active,false,omit))
            revoked(saved())
        } finally {
            MilaVault.clear(c)
            check(qa.emptyVault() && !Registry61.anyMic(c))
            report.putString("broadVault172","CLEARED")
        }
        qa.requireEmpty()
        report.putString("broad172","VERIFIED")
    }
}
