package pl.accessos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import java.util.WeakHashMap

/** Checks the foreground permission independently of any application, image
 * or one-shot action grant. No bearer, audio or utterance is kept here. */
internal object OwnerConsent106 {
    private const val PILOT="https://oai-runtime103---mila-example.invalid"
    internal const val PILOT74="https://oai-pilot74---mila-example.invalid"
    internal const val PILOT75="https://oai-stageclose---mila-example.invalid"
    // Bind the new pilot to one reviewed backend. MilaProfile also requires
    // exact equality with the build origin, including when reopening the vault.
    internal fun reviewedOrigin170(type:String,origin:String)=when {
        type=="pilot" && origin==PILOT74 -> PILOT74
        type=="pilot" && origin==PILOT75 -> PILOT75
        type=="mobileQa" && origin in setOf(
            "https://oai-stageiii---mila-example.invalid",
            PILOT75,
            "https://oai-stageiv---mila-example.invalid") -> origin
        else -> PILOT
    }
    val ORIGIN=reviewedOrigin170(BuildConfig.BUILD_TYPE,BuildConfig.MILA_ORIGIN)
    fun available(origin:String,recipient:Recipient70)=origin==ORIGIN && recipient.openai101

    // Only the vault owns the live map. Handles have identity semantics and
    // are not derived from the token. Never decrypt a profile per PCM frame.
    class Bindings {
        private val loaded=WeakHashMap<Any,String>()
        @Synchronized fun bind(handle:Any,namespace:String?) {
            require(!namespace.isNullOrBlank())
            loaded[handle]=namespace
        }
        @Synchronized fun invalidate() { loaded.clear() }
        @Synchronized fun matches(handle:Any,namespace:String?)=
            !namespace.isNullOrBlank() && loaded[handle]==namespace
    }

    fun live(identity:Boolean,privateMode:Boolean,unlocked:Boolean,interactive:Boolean,handoff:Boolean)=
        identity && !privateMode && unlocked && interactive && !handoff

    fun remoteVoice(profile:MilaProfile?,valid:(MilaProfile)->Boolean)=profile?.externalVoice==true &&
        (!profile.owner106 || runCatching { valid(profile) }.getOrDefault(false))

    fun current(context:Context,profile:MilaProfile):Boolean = runCatching {
        profile.owner106 && profile.access96==Access96.OWNER && profile.identityServer90 &&
            available(profile.origin,profile.processor) &&
            live(profile.identity90.current,VoicePrivacy96.local(context),context.dailyUnlocked(),
                context.getSystemService(PowerManager::class.java)?.isInteractive==true,Handoff91.blocked) &&
            MilaVault.currentOwner106(context,profile) && profile.identity90.current && !Handoff91.blocked
    }.getOrDefault(false)

    fun withAudio(profile:MilaProfile,scribe:Boolean=profile.scribe,
                  externalVoice:Boolean=profile.externalVoice):MilaProfile {
        require(profile.owner106 && profile.identity90.current)
        return MilaProfile(profile.origin,profile.bearer,externalVoice,scribe,profile.processor,
            orchestration71=true,identityServer90=profile.identityServer90,identity90=profile.identity90,
            access96=Access96.OWNER,owner106=true)
    }

    enum class Navigation { OFF, COMMANDS, CORRECTIONS }

    fun navigation(scribe:Boolean,permission:Boolean,mic:Boolean,overlap:Boolean)=when {
        !scribe || !permission || !mic -> Navigation.OFF
        overlap -> Navigation.CORRECTIONS
        else -> Navigation.COMMANDS
    }

    fun navigation(c:Context,profile:MilaProfile):Navigation {
        if(!profile.owner106 || !profile.scribe)return Navigation.OFF
        val permission=c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
        val mic=permission && Registry61.ownerMic(c,profile)
        return navigation(profile.scribe,permission,mic,mic && Registry61.ownerOverlap(c,profile))
    }

    const val NO_IMAGE="Przy włączonym mikrofonie nie prześlę obrazu do chmury."
    const val FULL_WINDOW171="To obraz całego okna aplikacji, bez zasłaniania fragmentów. "+
        "Jeśli telefon przeoczy prywatne dane, one też mogą trafić do OpenAI. "+
        "W trybie prywatnym, przy logowaniu, po wykryciu poufnych danych lub przy niepewnej ochronie Mila wstrzyma wysyłanie."
    const val IMAGE_OPTION168="Szeroki dostęp pozwala wysyłać do OpenAI obraz całego okna bez ponownego pytania. "+
        "Obejmuje też połączenie głosu z obrazem, jeśli osobno zezwolisz na mikrofon podczas sterowania."
    private const val IMAGE_LIMIT168="Bez dodatkowej zgody na głos i obraz w tej aplikacji nie prześlę obrazu do chmury przy włączonym mikrofonie. "+
        "Taką zgodę możesz nadać pojedynczo albo przez szeroki dostęp. W szerokim dostępie o obraz nie pytam ponownie. "+
        "Do analizy w chmurze obraz całego okna otrzyma tylko OpenAI. Nie otwieraj prywatnych okien. "+
        "Na czas zmiany okna i logowania wyłączę mikrofon."

    fun imageStatus168(scopes:Set<Owner106.Scope>,microphone:Boolean,voiceReady:Boolean):String {
        val combined=Owner106.Scope.VOICE_IMAGE168 in scopes
        val repeat=Owner106.Scope.REPEAT155 in scopes
        return when {
            microphone && !voiceReady -> "Dostęp do obrazu jest wstrzymany. Sprawdź uprawnienia mikrofonu i ustawienia głosu podczas sterowania."
            microphone && repeat -> "Dostęp do obrazu jest wstrzymany. Aby połączyć głos z obrazem, wyłącz zgodę na kolejne zadania bez pytania."
            microphone && !combined -> "Dostęp do obrazu jest wstrzymany. Wyłącz mikrofon podczas sterowania albo wyraź osobną zgodę na głos i obraz w tej aplikacji."
            microphone -> "Przed każdą sesją zapytam o obraz. Obraz całego okna może otrzymać OpenAI, a polecenia głosowe ElevenLabs Scribe. "+
                "Możesz cofnąć zgodę na łączenie głosu z obrazem. STOP na pasku przerywa zadanie."
            combined -> "Mikrofon podczas sterowania jest wyłączony. Zgoda na głos i obraz pozostaje zapisana dla tej aplikacji. "+
                "Przed każdą sesją zapytam o obraz."
            repeat -> "Mila może wysyłać obraz całego okna do OpenAI w kolejnych zadaniach bez ponownego pytania. Możesz wyłączyć tę zgodę osobno."
            else -> "Przed każdą sesją zapytam o obraz. Aby dodać głos, włącz mikrofon podczas sterowania i wróć tu po osobną zgodę."
        }
    }
    private const val GESTURE_RULES="Przy wyłączonym mikrofonie Mila może wykonać najwyżej jeden gest w zadaniu. "+
        "Może to być dotknięcie, przesunięcie palcem lub ustawienie suwaka. "+
        "Mila zapyta o zgodę na wysłanie obrazu i osobno o potwierdzenie konkretnego gestu. "+
        "Po geście może odczytać nowy nagłówek lokalnie. Cofnięcie zgody na obraz wyłącza też gesty."
    const val GESTURE="Zgoda dotyczy obrazu bez dostępnych elementów. "+GESTURE_RULES
    const val TITLED_GESTURE="Zgoda obejmie też planszę, na której jedynym dostępnym elementem jest nieaktywny tytuł identyczny z nazwą aplikacji. "+
        "Mila wykona gest wyłącznie poza całym pasem nagłówka. "+
        "Ten dodatkowy dostęp możesz wyłączyć osobno w sekcji Aplikacje właściciela. "+GESTURE_RULES
    const val VOICE_LOCAL="Mikrofon podczas sterowania wymaga osobnej zgody. "+
        "Gdy jest włączony, Mila może zapytać głosowo o jeden odczyt napisu. "+
        "Po potwierdzeniu wyłączy mikrofon przed analizą. Obraz i odczyt zostaną na telefonie. "+
        "Mila nie będzie słuchać do rozpoczęcia nowej rozmowy."
    const val LOCAL_OPTION="Po włączeniu odczytu napisu na telefonie możesz osobno włączyć pytanie głosowe dla tej aplikacji."

    const val LOCAL_READING = "Podczas odczytu publicznego wyniku powiedz „poczekaj”, po dwóch wibracjach „czytaj dalej”. Słucha tylko telefon."

    fun navigationConsent(overlap:Boolean,recipient:String)=buildString {
        if(overlap) {
            append("Podczas sterowania możesz podać poprawkę w trakcie zapowiedzi. Telefon spróbuje rozpoznać ją lokalnie. ")
            append("Dźwięk tej poprawki zostanie na telefonie. Jej tekst może otrzymać przez serwer w Warszawie $recipient. ")
            append("Zwykłe polecenia nadal rozpoznaje ElevenLabs Scribe. ")
            append("Poprawka nie zatwierdza czynności. Po odsłuchu osobno poproś o wznowienie. ")
        } else {
            append("Podczas sterowania mikrofon może słuchać także w innych dozwolonych aplikacjach. ")
            append("Głos i dźwięki tła otrzyma przez serwer w Warszawie ElevenLabs Scribe, a tekst poleceń $recipient. ")
            append("Możesz przerwać zapowiedź głosem. Po dwóch wibracjach powtórz polecenie. ")
        }
        append("$LOCAL_READING $IMAGE_LIMIT168 ")
        append("Gdy dozwolone okno jest stabilne, możesz zapytać o postęp, wstrzymać zadanie lub je anulować. Potwierdź dopiero po odsłuchu. "+
            "Nowy cel wymaga nowej prośby. Odczyt napisu po wyłączeniu mikrofonu przez Milę wymaga osobnej zgody dla aplikacji. ")
        append("Używaj tylko danych testowych. Zgodę cofniesz w sekcji Aplikacje właściciela. STOP na pasku kończy zadanie.")
    }

    fun notice(scribe:Boolean,externalVoice:Boolean,navigation:Navigation=Navigation.OFF)=buildString {
        require(scribe || navigation==Navigation.OFF)
        append("Profil właściciela. OpenAI otrzyma bieżące pytanie, nazwy dozwolonych aplikacji i publiczne elementy ekranów. ")
        append("Obraz możesz udostępnić osobno albo przez szeroki dostęp z wyjątkami. Wpisywanie tekstu i sterowanie przełącznikami lub suwakami zależą od udzielonych zgód. ")
        if(scribe)append("ElevenLabs Scribe otrzyma głos i dźwięki tła. ")
        else append("Mowę rozpozna telefon. ")
        if(navigation!=Navigation.OFF) {
            append("Podczas sterowania mikrofon może pozostać włączony. Tekst poleceń otrzyma OpenAI. $IMAGE_LIMIT168 ")
            append("$LOCAL_READING ")
            append("Za osobną zgodą przed odczytem napisu na telefonie wyłączę mikrofon do nowej rozmowy. Zadanie przerwiesz przyciskiem STOP na pasku. ")
            if(navigation==Navigation.CORRECTIONS)append("Poprawki w trakcie zapowiedzi rozpoznam lokalnie. Ich tekst może otrzymać OpenAI. ")
        } else append("Podczas sterowania mikrofon będzie wyłączony. Jeśli włączysz szeroki dostęp, pełne okna objętych nim aplikacji mogą trafiać do OpenAI bez ponownego pytania. ")
        if(externalVoice)append("ElevenLabs Flash może otrzymać tekst odpowiedzi modelu. ")
        append("Nie podawaj haseł. Dotknij Mów, żeby zacząć. Stop kończy rozmowę.")
    }
}
