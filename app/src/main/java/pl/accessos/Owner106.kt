package pl.accessos

import android.content.Context
import android.os.Build
import java.util.WeakHashMap

/** OWNER 106 only. App permissions are ceilings, never a request, a task
 * or confirmation of an individual action. */
internal object Owner106 {
    enum class Scope(val title:String) {
        BROWSE("przeglądanie menu, list i szczegółów"),
        EDIT("wpisywanie po potwierdzeniu"),
        LOCAL_READ("odczyt napisu z obrazu na telefonie"),
        IMAGE("przesyłanie obrazu całego okna do analizy"),
        CONTROLS("sterowanie przełącznikami i suwakami"),
        VOICE_LOCAL("pytanie głosowe przed odczytem napisu"),
        GESTURE("gest na obrazie bez dostępnych elementów po potwierdzeniu"),
        TITLED_GESTURE("gest na planszy z tytułem aplikacji po potwierdzeniu"),
        HYBRID149("obraz całego okna i jego opis dla OpenAI po zgodzie na zadanie"),
        SEARCH152("wyszukiwanie w aplikacji bez każdorazowego pytania"),
        REPEAT155("wysyłanie obrazu całego okna do OpenAI bez pytania w kolejnych zadaniach"),
        WEB_TABS165("przełączanie kart na publicznych stronach wewnątrz aplikacji"),
        VOICE_IMAGE168("sterowanie głosem podczas analizy obrazu")
    }

    private val gestures=setOf(Scope.GESTURE,Scope.TITLED_GESTURE)

    data class Choice(val mode:Access61,val autoTabs:Boolean=false,val scopes:Set<Scope> = emptySet()) {
        fun summary()=buildList {
            add(if(mode==Access61.NAV)"odczyt i przewijanie" else "odczyt")
            if(autoTabs)add("automatyczna zmiana kart")
            Scope.entries.filter { it in scopes }.forEach {
                if(it!=Scope.HYBRID149 || Scope.REPEAT155 !in scopes)add(it.title)
            }
        }.joinToString(", ")

        fun action(before:Choice?):String {
            if(before==null)return "Wybierz "+summary()
            if(before.mode!=mode)return "Wybierz "+summary()+when {
                Scope.VOICE_IMAGE168 in before.scopes && Scope.VOICE_IMAGE168 !in scopes ->
                    ". Wyłącz sterowanie głosem podczas analizy obrazu"
                Scope.REPEAT155 in before.scopes && Scope.REPEAT155 !in scopes ->
                    ". Wyłącz zgodę na kolejne zadania bez pytania"
                else -> ""
            }
            if(Scope.VOICE_IMAGE168 in before.scopes && Scope.HYBRID149 !in scopes)
                return if(Scope.WEB_TABS165 in before.scopes)
                    "Wyłącz obraz, sterowanie głosem przy obrazie i przełączanie kart stron"
                else "Wyłącz obraz i sterowanie głosem przy obrazie"
            if(Scope.WEB_TABS165 in before.scopes && Scope.WEB_TABS165 !in scopes)
                return when {
                    Scope.HYBRID149 !in scopes -> "Wyłącz obraz i przełączanie kart stron"
                    Scope.BROWSE !in scopes -> "Wyłącz przeglądanie i przełączanie kart stron"
                    else -> "Wyłącz przełączanie kart stron"
                }
            if(Scope.REPEAT155 in before.scopes && Scope.HYBRID149 !in scopes)
                return "Wyłącz obraz i zgodę na kolejne zadania bez pytania"
            if(Scope.VOICE_LOCAL in before.scopes && Scope.LOCAL_READ !in scopes)
                return "Wyłącz odczyt napisu i pytanie głosowe"
            if(Scope.GESTURE in before.scopes && Scope.IMAGE !in scopes)
                return "Wyłącz przesyłanie obrazu i gesty na planszy"
            if(Scope.TITLED_GESTURE in before.scopes && Scope.GESTURE !in scopes)
                return "Wyłącz gesty na planszy bez tytułu i na planszy z tytułem"
            val name=if(before.autoTabs!=autoTabs)"automatyczną zmianę kart" else
                Scope.entries.single { (it in before.scopes)!=(it in scopes) }.title
            return (if(before.autoTabs && !autoTabs || scopes.size<before.scopes.size)"Wyłącz " else "Włącz ")+name
        }

        fun notice(recipient:String,microphone:Boolean=false,network:Boolean=false)=buildString {
            append("Wybrano "+summary()+". ")
            if(Scope.WEB_TABS165 in scopes)append("Mila może przełączać rozpoznane zakładki w obrębie strony. "+
                "Zgoda nie obejmuje formularzy, zakupów ani otwierania dowolnych linków. ")
            if(network) {
                append("Ta aplikacja ma dostęp do internetu. Używaj tylko publicznych stron bez konta, logowania i formularzy. ")
                if(Scope.HYBRID149 !in scopes)append("Mila nie wyśle obrazów ekranu. ")
            }
            append("Nazwę aplikacji i publiczne etykiety ekranu otrzyma przez serwer w Warszawie "+recipient+". ")
            if(Scope.HYBRID149 in scopes) {
                if(Scope.REPEAT155 in scopes) {
                    append("Zgoda dotyczy tylko odczytu obrazu tej aplikacji bez uprawnienia do internetu. "+
                        "W kolejnych zadaniach tego właściciela Mila może bez ponownego pytania przesyłać do OpenAI "+
                        "obraz publicznego okna i układ elementów w wielu krokach. "+
                        "Zgoda nie uruchamia zadania ani nie pozwala na nowe czynności. "+
                        "W sekcji Aplikacje właściciela możesz przywrócić pytanie przed każdą sesją albo wyłączyć obraz. ")
                }else append("Po osobnej zgodzie na jedną sesję Mila może w wielu krokach wysyłać do "+recipient+
                    " obraz publicznego okna i układ jego elementów, także ze stron internetowych wewnątrz aplikacji. ")
                append(OwnerConsent106.FULL_WINDOW171+" "+
                    "Zależnie od ustawień serwera obraz może analizować model Terra lub Sol firmy OpenAI. "+
                    "Wybieraj wyłącznie publiczne treści bez logowania. "+
                    "Zgodę cofniesz w ustawieniach tej aplikacji w sekcji Aplikacje właściciela. ")
                if(Scope.VOICE_IMAGE168 in scopes) {
                    append("W każdym zadaniu Mila zapyta o zgodę na wysyłanie obrazu. ")
                    append("Gdy sterowanie głosem jest włączone, możesz odpowiedzieć głosowo. ")
                    append("Mikrofon pozostanie wtedy aktywny w stabilnym publicznym oknie. ")
                    append("Głos i dźwięki tła otrzyma przez serwer w Warszawie ElevenLabs Scribe, a tekst poleceń i obraz $recipient. ")
                    append("Mila przerwie nasłuch podczas zmiany okna i odetnie dostęp przy logowaniu. ")
                    append("Zgodę na głos przy obrazie możesz cofnąć osobno dla tej aplikacji. ")
                } else if(microphone)
                    append("Dostęp do obrazu pozostanie wstrzymany. Aby go użyć, osobno włącz sterowanie głosem przy obrazie albo wyłącz mikrofon. ")
                else append("Mikrofon podczas sterowania musi być wyłączony. ")
                if(mode==Access61.READ)append("Tylko odczyt. Bez klikania ani przewijania. ")
                else if(Scope.BROWSE !in scopes)append("Mila może odczytywać i przewijać widok. ")
                append("Bez wpisywania i zmieniania danych. ")
            }
            if(autoTabs && Scope.BROWSE in scopes)append("Mila może też zmieniać karty przez przewijanie stron. ")
            if(Scope.BROWSE in scopes)
                append("Mila może otwierać rozpoznane sekcje i wracać. Zapyta przed wyborem wiersza lub filtra. ")
            if(Scope.EDIT in scopes)append("Przed wpisaniem do pustego pola Mila przeczyta tekst i zapyta o zgodę. ")
            if(Scope.SEARCH152 in scopes)append("Mila może bez dodatkowego pytania wpisać dosłowny, bezpieczny fragment Twojego polecenia "+
                "tylko w puste pole wyszukiwania rozpoznane przez Androida w tej aplikacji bez internetu. "+
                "Nie podawaj prywatnych danych. Wyszukiwanie wyłączysz osobno w sekcji Aplikacje właściciela. ")
            if(Scope.CONTROLS in scopes)append("Do "+recipient+" może trafić też stan przełącznika lub wartość suwaka. "+
                "Przed każdą zmianą Mila zapyta o potwierdzenie. Zgodę cofniesz w sekcji Aplikacje właściciela. ")
            if(Scope.VOICE_LOCAL in scopes)append(OwnerConsent106.VOICE_LOCAL+" ")
            else if(Scope.LOCAL_READ in scopes) {
                if(Scope.IMAGE in scopes && !microphone)
                    append("Gdy dostępne są obie metody, Mila zaproponuje odczyt na telefonie albo zapyta o wysłanie obrazu. " +
                        "Zgoda na odczyt lokalny nie pozwala wysłać obrazu. ")
                else append("Rozpoznawanie napisu i jego odczyt odbędą się na telefonie. ")
                if(microphone)append("Przed odczytem wyłącz mikrofon w ustawieniach sterowania. ")
            }
            if(Scope.IMAGE in scopes)append("Po dodatkowej zgodzie Mila prześle obraz publicznego okna do "+recipient+
                ". "+OwnerConsent106.FULL_WINDOW171+" Używaj tylko odizolowanego urządzenia testowego. ")
            if(microphone && Scope.IMAGE in scopes)append(OwnerConsent106.NO_IMAGE+" ")
            if(Scope.TITLED_GESTURE in scopes)append(OwnerConsent106.TITLED_GESTURE+" ")
            else if(Scope.GESTURE in scopes)append(OwnerConsent106.GESTURE+" ")
            if(Scope.REPEAT155 in scopes)
                append("Zgoda zastąpi poprzednią i obowiązuje do cofnięcia w ramach tego parowania. "+
                    "STOP na pasku przerywa zadanie, ale nie cofa zgody.")
            else append("Dostęp zastąpi poprzedni i potrwa do cofnięcia. STOP na pasku przerywa zadanie.")
        }
    }

    // Review only a freshly inspected launcher candidate. These scopes can
    // also come from individual grants. They never prove collective consent
    // or enable a recorder. Both are checked independently at point of use.
    fun broad172(g:Grant61):Choice? {
        if (g.mode!=Access61.READ || g.autoTabs || !eligible(g)) return null
        val clock=g.pkg==Apps60.packages["clock"]
        val image=if (clock) emptySet() else setOf(Scope.HYBRID149,Scope.VOICE_IMAGE168)
        if (!g.publicOnly157) {
            val scopes=if (clock) emptySet() else image+Scope.BROWSE+Scope.WEB_TABS165
            if (compatible(g.copy(mode=Access61.NAV),scopes,qa=false))
                return Choice(Access61.NAV,scopes=scopes)
        }
        return Choice(Access61.READ,scopes=image).takeIf { compatible(g,image,qa=false) }
    }

    // Eligibility alone never authorizes a gesture. This is separate from the
    // individual, lab-only IMAGE/GESTURE scopes and cannot be selected there.
    internal fun broadGesture174(g:Grant61)=!g.network && broadNavigation(g)

    internal fun broadWebScroll175(g:Grant61)=g.network && broadNavigation(g) && g.allows("up") && g.allows("down")

    // Broad search uses its own reviewed pins. Never add network set_text
    // to the individual SEARCH152 scope or to ordinary image permissions.
    internal fun broadSearch176(g:Grant61)=g.pkg !in Apps60.packages.values && broadNavigation(g)

    private fun broadNavigation(g:Grant61):Boolean {
        if (g.mode!=Access61.NAV || g.publicOnly157) return false
        val choice=broad172(g.copy(mode=Access61.READ)) ?: return false
        return choice.mode==g.mode && Scope.HYBRID149 in choice.scopes && Scope.BROWSE in choice.scopes
    }

    fun choices(g:Grant61,current:Choice?,qa:Boolean,microphone:Boolean=false,ownerMic168:Boolean=false):List<Choice> = buildList {
        if(!eligible(g))return@buildList
        // Image sharing is an individual decision. It never implicitly upgrades
        // a read grant to navigation or a group grant to a screen grant.
        val picture=Choice(Access61.READ,scopes=setOf(Scope.HYBRID149))
        if(g.publicOnly157) {
            if(current==null)add(picture)
            else if(Scope.VOICE_IMAGE168 in current.scopes)add(picture)
            else if(current==picture && microphone && ownerMic168)
                add(picture.copy(scopes=picture.scopes+Scope.VOICE_IMAGE168))
            return@buildList
        }
        if(current==null) {
            add(Choice(Access61.READ))
            add(picture)
            add(if(g.network) Choice(Access61.NAV,scopes=setOf(Scope.BROWSE)) else Choice(Access61.NAV))
            return@buildList
        }
        val old=current.scopes
        if(current.mode==Access61.NAV) {
            add(Choice(Access61.READ,scopes=old.intersect(setOf(Scope.LOCAL_READ,Scope.VOICE_LOCAL))))
            if(Scope.HYBRID149 in old)add(picture)
            add(current.copy(autoTabs=!current.autoTabs))
        }else if(g.network && old.isEmpty()) {
            add(Choice(Access61.NAV,scopes=setOf(Scope.BROWSE)))
        }else if(Scope.VOICE_IMAGE168 !in old)add(current.copy(mode=Access61.NAV,scopes=old-Scope.REPEAT155))
        for(scope in Scope.entries) {
            val next=when {
                scope !in old -> old+scope
                scope==Scope.LOCAL_READ -> old-scope-Scope.VOICE_LOCAL
                scope==Scope.IMAGE -> old-scope-gestures
                scope==Scope.GESTURE -> old-gestures
                scope==Scope.HYBRID149 -> old-scope-Scope.REPEAT155-Scope.WEB_TABS165-Scope.VOICE_IMAGE168
                scope==Scope.BROWSE -> old-scope-Scope.WEB_TABS165
                else -> old-scope
            }
            if(gestureChangeAllowed(old,next,microphone) && repeatChangeAllowed(old,next,microphone) &&
                voiceChange168(old,next,microphone && ownerMic168) &&
                !(microphone && scope==Scope.WEB_TABS165 && scope !in old))
                add(current.copy(scopes=next))
        }
    }.filter { (!microphone || ownerMic168 || Scope.HYBRID149 !in it.scopes ||
            current!=null && Scope.VOICE_IMAGE168 in current.scopes && current.scopes.containsAll(it.scopes)) &&
        compatible(g.copy(mode=it.mode,autoTabs=it.autoTabs),it.scopes,qa) }.distinct()

    private val packageName=Regex("[a-zA-Z][a-zA-Z0-9_]*(?:[.][a-zA-Z][a-zA-Z0-9_]*)+")
    fun eligible(g:Grant61):Boolean {
        if (g.assisted95 || g.signer.isBlank() || g.version<0 ||
            !packageName.matches(g.pkg) || !g.publicLabel157() ||
            Explore83.riskyTitle(g.label) ||
            g.mode !in setOf(Access61.READ,Access61.NAV) || !g.allows("done")) return false
        if (g.pkg==Apps60.packages["clock"]) return !g.network && !g.autoTabs && LocalFrame106.publicText(g.label)
        // Grant61.inspect checks the full package and service permission set at
        // discovery, save and live use. Eligibility alone never activates a grant.
        return (if(g.network) !g.autoTabs else Owner105.eligible(g)) && LocalFrame106.publicApp(g) &&
            OwnerProtocol106.apps(listOf("app_"+g.alias))
    }

    // takeScreenshotOfWindow is available from API 34. Never fall back
    // to the display-wide screenshot API. No device or emulator fingerprint.
    internal fun windowImages() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    // Only the legacy experimental canvas/gesture protocol uses the lab build.
    internal fun gestureLab() = BuildConfig.BUILD_TYPE=="mobileQa" && windowImages()
    internal fun canStore157(scopes:Set<Scope>) =
        (Scope.HYBRID149 !in scopes || windowImages()) &&
        (scopes.none { it in gestures || it==Scope.IMAGE } || gestureLab())

    fun compatible(g:Grant61,scopes:Set<Scope>,qa:Boolean):Boolean {
        if(!eligible(g))return false
        if(g.publicOnly157 && (!g.network || g.mode!=Access61.READ || Scope.HYBRID149 !in scopes ||
            scopes.any { it!=Scope.HYBRID149 && it!=Scope.VOICE_IMAGE168 }))return false
        if(g.network && Scope.HYBRID149 !in scopes)
            return if(g.mode==Access61.READ)scopes.isEmpty() else scopes==setOf(Scope.BROWSE)
        return scopes.isEmpty() || g.pkg !in Apps60.packages.values && scopes.all {
            when(it) {
                Scope.BROWSE,Scope.EDIT,Scope.CONTROLS -> g.mode==Access61.NAV
                Scope.LOCAL_READ -> !g.autoTabs
                Scope.IMAGE -> qa && !g.autoTabs && g.mode==Access61.NAV
                Scope.VOICE_LOCAL -> Scope.LOCAL_READ in scopes && Scope.IMAGE !in scopes
                Scope.GESTURE -> Scope.IMAGE in scopes && Scope.VOICE_LOCAL !in scopes
                Scope.TITLED_GESTURE -> Scope.GESTURE in scopes
                Scope.HYBRID149 -> (!g.autoTabs || (!g.network && g.mode==Access61.NAV &&
                        Scope.BROWSE in scopes && Scope.REPEAT155 !in scopes)) &&
                    g.mode in setOf(Access61.READ,Access61.NAV) &&
                    scopes.all { scope -> scope==Scope.HYBRID149 || scope==Scope.BROWSE || scope==Scope.REPEAT155 ||
                        scope==Scope.WEB_TABS165 || scope==Scope.VOICE_IMAGE168 }
                Scope.VOICE_IMAGE168 -> Scope.HYBRID149 in scopes && Scope.REPEAT155 !in scopes
                Scope.WEB_TABS165 -> !g.autoTabs && !g.publicOnly157 && g.mode==Access61.NAV &&
                    Scope.HYBRID149 in scopes && Scope.BROWSE in scopes && Scope.REPEAT155 !in scopes
                Scope.REPEAT155 -> !g.network && Scope.HYBRID149 in scopes
                Scope.SEARCH152 -> !g.network && !g.autoTabs && g.mode==Access61.NAV &&
                    scopes.all { scope -> scope==Scope.SEARCH152 || scope==Scope.BROWSE }
            }
        }
    }

    // Saving a standing image consent is a separate review of an existing
    // hybrid permission. Removing it never requires microphone access.
    internal fun repeatChangeAllowed(before:Set<Scope>,next:Set<Scope>,microphone:Boolean):Boolean =
        Scope.REPEAT155 !in next || !microphone && Scope.VOICE_IMAGE168 !in before && Scope.VOICE_IMAGE168 !in next &&
            Scope.HYBRID149 in before && Scope.HYBRID149 in next &&
            (Scope.REPEAT155 in before || next==before+Scope.REPEAT155)

    // microphone here is the live owner permission with the DEV recorder off.
    // Adding voice reviews just that change. Removing it never needs a recorder.
    internal fun voiceChange168(before:Set<Scope>,next:Set<Scope>,microphone:Boolean):Boolean =
        Scope.VOICE_IMAGE168 !in next || Scope.HYBRID149 in before && Scope.HYBRID149 in next &&
            Scope.REPEAT155 !in before && Scope.REPEAT155 !in next &&
            (if(Scope.VOICE_IMAGE168 in before) before.containsAll(next)
             else microphone && next==before+Scope.VOICE_IMAGE168)

    // Review and save the extension on its own, after the base gesture grant.
    // A microphone enabled in the meantime must still allow revocation.
    internal fun gestureChangeAllowed(before:Set<Scope>,next:Set<Scope>,microphone:Boolean):Boolean {
        if(microphone && gestures.any { it in next && it !in before })return false
        if(Scope.TITLED_GESTURE in next && Scope.TITLED_GESTURE !in before)
            return Scope.GESTURE in before && Scope.IMAGE in before && next==before+Scope.TITLED_GESTURE
        return true
    }

    // A 105 record, an old parked app, or a stale namespace never decodes.
    private val id=Regex("[0-9a-f]{32}")
    data class Permit(val grant:Grant61,val namespace:String,val scopes:Set<Scope>) {
        fun allows(scope:Scope,microphone:Boolean,ownerMic168:Boolean=false)=scope in scopes &&
            (!microphone || Scope.HYBRID149 !in scopes || ownerMic168 && Scope.VOICE_IMAGE168 in scopes &&
                Scope.REPEAT155 !in scopes) &&
            (scope!=Scope.VOICE_IMAGE168 || microphone && ownerMic168 && Scope.HYBRID149 in scopes) &&
            (scope!=Scope.REPEAT155 || !grant.network && Scope.HYBRID149 in scopes) &&
            (scope !in gestures || !microphone && Scope.IMAGE in scopes && Scope.GESTURE in scopes)

        // Keep the original scope-specific discriminator. All remote images,
        // including lab gestures and standing consents, need a new review.
        private val scopeVersion get()=when {
            Scope.VOICE_IMAGE168 in scopes -> "168"
            Scope.WEB_TABS165 in scopes -> "165"
            Scope.HYBRID149 in scopes -> "157"
            Scope.SEARCH152 in scopes -> "152"
            grant.network -> "149"
            else -> OwnerProtocol106.VERSION
        }
        private val version get()=if(Scope.IMAGE in scopes || Scope.HYBRID149 in scopes)
            "171.$scopeVersion" else scopeVersion
        fun record(pair:String)=listOf(version,pair,namespace,
            Scope.entries.filter { it in scopes }.joinToString(","){it.name},
            grant.mode.name,grant.pin).joinToString("|")
    }

    fun decode(g:Grant61,ns:String?,pair:String?,raw:String?,qa:Boolean):Permit? {
        if (ns==null || !id.matches(ns) || pair==null || !id.matches(pair) || raw==null) return null
        val names=raw.split('|',limit=5).getOrNull(3)?.split(',') ?: return null
        val scopes=Scope.entries.filterTo(mutableSetOf()) { it.name in names }
        return Permit(g,ns,scopes).takeIf { it.record(pair)==raw && compatible(g,scopes,qa) }
    }

    // For removal only. Launcher candidates are inspected as READ even when
    // the expired entry was NAV. Never offer an old record to the runtime.
    internal fun expiredImage171(entry:Grant61,ns:String?,pair:String?,raw:String?):Boolean {
        if(ns==null || !id.matches(ns) || pair==null || !id.matches(pair) || raw==null)return false
        val parts=raw.split('|',limit=6)
        if(parts.size!=6 || parts[0] !in setOf("106","157","165","168") ||
            parts[1]!=pair || parts[2]!=ns || parts[5]!=entry.pin)return false
        val mode=Access61.entries.singleOrNull { it.name==parts[4] } ?: return false
        val names=parts[3].split(',')
        val scopes=Scope.entries.filterTo(mutableSetOf()) { it.name in names }
        val g=entry.copy(mode=mode)
        return Permit(g,ns,scopes).record(pair)=="171.$raw" && compatible(g,scopes,qa=true)
    }

    // Sample only for the current registry check. The older DEV microphone
    // and an unreadable audio record never authorize a combined session.
    private fun ownerAudio168(c:Context,profile:MilaProfile)=
        Registry61.ownerMic(c,profile) && !Registry61.microphone(c)

    private class Audio168(c:Context,profile:MilaProfile) {
        private val microphone by lazy { Registry61.anyMic(c) }
        private val owner by lazy { microphone && ownerAudio168(c,profile) }

        fun allows(permit:Permit,scope:Scope):Boolean {
            val hybrid=Scope.HYBRID149 in permit.scopes
            return permit.allows(scope,(scope in gestures || hybrid) && microphone,hybrid && owner)
        }

        fun available(permit:Permit)=Scope.HYBRID149 !in permit.scopes || allows(permit,Scope.HYBRID149)
    }

    // Only the app and scope snapshot lives in memory. An outstanding request
    // cannot migrate to another task, pairing, installed version or permission.
    class Visit(private val handle:Any,grants:Map<String,Permit>,private val binding:Any) {
        private val saved=grants.toMap()
        private val tools=saved.keys.sorted().map { "app_"+it }+"control61"
        private var taskId:String?=null
        fun create(goal:String):Task50 {
            check(taskId==null && OwnerProtocol106.apps(tools.dropLast(1)))
            return Task50(goal,tools).also { task ->
                taskId=task.id
                task.applications95=saved.mapValues { (_,p) -> Offer95(p.grant,p.namespace) }
            }
        }
        // Recheck the frozen app identities and permission generations on every
        // use. Do not query unrelated installed packages on each voice frame.
        fun live167(c:Context,profile:MilaProfile):Map<String,Permit> {
            if (!Apps60.consented(c) || NavService.current==null) return emptyMap()
            val audio=Audio168(c,profile)
            return saved.filterValues { permit ->
                Registry61.current(c,permit.grant) && Owner106.saved(c,permit.grant)==permit && audio.available(permit)
            }
        }
        fun valid(user:Any,task:Task50,live:Map<String,Permit>,connection:Any?,
                  route:Map<String,Grant61>?=null):Boolean =
            user===handle && connection===binding && task.id==taskId &&
                task.offered==tools && task.applications95.keys==saved.keys &&
                saved.all { (alias,p) -> live[alias]==p &&
                    task.applications95[alias]?.matches(p.grant,p.namespace)==true } &&
                (route==null || route.isNotEmpty() && route.all { (alias,g) -> saved[alias]?.grant==g })
    }

    private val visits=WeakHashMap<Task50,Visit>()
    fun saved(c:Context,g:Grant61):Permit? = decode(g,Registry61.namespace82(c,g),MilaVault.generation82(c),
        Registry61.record106(c,g),gestureLab())?.takeIf { canStore157(it.scopes) }

    private fun active(c:Context,profile:MilaProfile):Map<String,Permit> {
        if (!Apps60.consented(c) || NavService.current==null) return emptyMap()
        val audio=Audio168(c,profile)
        return Registry61.grants(c).mapNotNull { (alias,g) ->
            saved(c,g)?.takeIf(audio::available)?.let { alias to it }
        }.toMap()
    }

    // Local only. A clarification is bound to the entire active catalogue,
    // including grants which will never become tools of the selected task.
    internal class Catalog167(private val user:Any, private val binding:Any?, private val pair:String,
                              grants:Map<String,Permit>) {
        private val saved=grants.mapValues { (_,p) -> p.copy(scopes=p.scopes.toSet()) }
        val empty get()=saved.isEmpty()

        override fun equals(other:Any?)=other is Catalog167 && user===other.user && binding===other.binding &&
            pair==other.pair && saved==other.saved
        override fun hashCode()=31*(31*System.identityHashCode(user)+System.identityHashCode(binding))+
            31*pair.hashCode()+saved.hashCode()
        override fun toString()="[katalog aplikacji]"

        fun current(c:Context,profile:MilaProfile)=OwnerConsent106.current(c,profile) &&
            user===profile.ownerHandle106 && binding===NavService.connection106 && pair==MilaVault.generation82(c)

        fun visit(goal:String,lookup167:String?=null,needName167:((Any)->Unit)?=null):Visit? {
            if(binding==null || empty) return null
            fun fits(aliases:Set<String>)=OwnerProtocol106.apps(aliases.map { "app_"+it })
            if(lookup167==null && fits(saved.keys)) return Visit(user,saved,binding)
            val apps=saved.mapValues { it.value.grant }
            val selected=if(lookup167==null) OwnerCatalog167.select(apps,goal)
                else OwnerCatalog167.exact167(apps,lookup167)?.takeIf { it.size==1 }
            if(selected==null || !saved.keys.containsAll(selected) || !fits(selected)) {
                needName167?.invoke(this)
                return null
            }
            return Visit(user,saved.filterKeys { it in selected },binding)
        }
    }

    private fun catalog167(c:Context,profile:MilaProfile):Catalog167? = synchronized(Registry61) {
        if (!OwnerConsent106.current(c,profile)) return null
        val user=profile.ownerHandle106 ?: return null
        val pair=MilaVault.generation82(c) ?: return null
        val binding=NavService.connection106
        Catalog167(user,binding,pair,active(c,profile)).takeIf { it.current(c,profile) }
    }

    fun catalogToken167(c:Context,profile:MilaProfile):Any? = runCatching {
        catalog167(c,profile)?.takeUnless { it.empty }
    }.getOrNull()

    fun task(c:Context,profile:MilaProfile,goal:String,lookup167:String?=null,
             needName167:((Any)->Unit)?=null):Task50? = runCatching {
        val catalog=catalog167(c,profile) ?: return null
        if (catalog.empty && lookup167==null) return Task50(goal,emptyList())
        val visit=catalog.visit(goal,lookup167,needName167) ?: return null
        val task=visit.create(goal)
        if (!catalog.current(c,profile)) return null
        synchronized(visits) { visits[task]=visit }
        task
    }.getOrNull()

    fun finish(task:Task50) { synchronized(visits) { visits.remove(task) } }

    fun current(c:Context,profile:MilaProfile,task:Task50):Boolean =
        checkCurrent(c,profile,task,null)

    fun currentScope(c:Context,profile:MilaProfile,task:Task50,grants:Map<String,Grant61>):Boolean =
        checkCurrent(c,profile,task,grants)

    private fun checkCurrent(c:Context,profile:MilaProfile,task:Task50,route:Map<String,Grant61>?):Boolean {
        val ok=runCatching {
            if (!OwnerConsent106.current(c,profile)) return@runCatching false
            if (task.offered.isEmpty()) return@runCatching route==null && task.applications95.isEmpty()
            val user=profile.ownerHandle106 ?: return@runCatching false
            val visit=synchronized(visits) { visits[task] } ?: return@runCatching false
            synchronized(Registry61) {
                val connection=NavService.connection106
                visit.valid(user,task,visit.live167(c,profile),connection,route) && OwnerConsent106.current(c,profile) &&
                    connection===NavService.connection106 && synchronized(visits) { visits[task]===visit }
            }
        }.getOrDefault(false)
        if (!ok) finish(task)
        return ok
    }

    // Check alongside current(task) at offer, acceptance and final use. The
    // controller keeps STOP and one-shot confirmation at the dispatch boundary.
    // Same signed package, permit and voice state for both requirements.
    // The sample expires when this synchronous registry check returns.
    fun imageScopes(c:Context,profile:MilaProfile,g:Grant61)=
        has(c,profile,g,Scope.HYBRID149,requireBrowse=g.autoTabs)

    private fun has(c:Context,profile:MilaProfile,g:Grant61,scope:Scope,requireBrowse:Boolean=false)=runCatching {
        synchronized(Registry61) {
            OwnerConsent106.current(c,profile) && Apps60.consented(c) && NavService.current!=null &&
                Registry61.current(c,g) && saved(c,g)?.let {
                    val audio=Audio168(c,profile)
                    audio.allows(it,scope) && (!requireBrowse || audio.allows(it,Scope.BROWSE))
                }==true &&
                OwnerConsent106.current(c,profile)
        }
    }.getOrDefault(false)

    fun browse(c:Context,profile:MilaProfile,g:Grant61)=has(c,profile,g,Scope.BROWSE)
    fun search(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.SEARCH152)
    fun edit(c:Context,profile:MilaProfile,g:Grant61)=has(c,profile,g,Scope.EDIT)
    fun controls(c:Context,profile:MilaProfile,g:Grant61)=has(c,profile,g,Scope.CONTROLS)
    fun localRead(c:Context,profile:MilaProfile,g:Grant61)=has(c,profile,g,Scope.LOCAL_READ)
    // App scope only. The controller checks the independent microphone grant,
    // the user's single confirmation and recorder release before local capture.
    fun voiceLocal(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.VOICE_LOCAL)
    fun image(c:Context,profile:MilaProfile,g:Grant61)=has(c,profile,g,Scope.IMAGE)
    fun webTabs165(c:Context,profile:MilaProfile,g:Grant61):Boolean=
        g.mode==Access61.NAV && has(c,profile,g,Scope.WEB_TABS165) && hybrid(c,profile,g) && browse(c,profile,g)
    fun hybrid(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.HYBRID149)
    fun voiceImage168(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.VOICE_IMAGE168)
    fun repeatImage155(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.REPEAT155)
    fun gesture(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.GESTURE)
    fun titledGesture(c:Context,profile:MilaProfile,g:Grant61):Boolean=has(c,profile,g,Scope.TITLED_GESTURE)

    fun change(c:Context,profile:MilaProfile,entry:Grant61,choice:Access61?,autoTabs:Boolean=false,
               scopes:Set<Scope> = emptySet()) = runCatching {
        val requested=scopes.toSet()
        synchronized(Registry61) {
            // Recheck after the spoken review. An inactive saved gesture can
            // still be removed, or left untouched while another scope changes.
            if(choice!=null && requested.any { it in gestures }) {
                val before=saved(c,entry.copy(mode=choice,autoTabs=autoTabs))?.scopes.orEmpty()
                if(!gestureChangeAllowed(before,requested,Registry61.anyMic(c)))return@synchronized false
            }
            if(choice!=null && (Scope.WEB_TABS165 in requested || Scope.VOICE_IMAGE168 in requested)) {
                val app=entry.copy(mode=choice,autoTabs=autoTabs)
                val before=saved(c,app)?.scopes ?:return@synchronized false
                if(!Registry61.current(c,app) || !windowImages() ||
                    !voiceChange168(before,requested,ownerAudio168(c,profile)))return@synchronized false
                if(Scope.WEB_TABS165 in requested && Scope.WEB_TABS165 !in before &&
                    (requested!=before+Scope.WEB_TABS165 || Registry61.anyMic(c)))return@synchronized false
            }
            if(choice!=null && Scope.REPEAT155 in requested) {
                val app=entry.copy(mode=choice,autoTabs=autoTabs)
                val before=saved(c,app)?.scopes ?:return@synchronized false
                if(!repeatChangeAllowed(before,requested,Registry61.anyMic(c)) ||
                    !Registry61.current(c,app) || !windowImages())return@synchronized false
            }
            Registry61.change106(c,profile,entry,choice,autoTabs,requested)
        }
    }.getOrDefault(false)
}
