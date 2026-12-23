# Bezpieczeństwo rozmowy i odzyskiwanie kontroli

Stan na 23 grudnia 2026 r. Przegląd kodu 0.2.0, scenariuszy i dokumentacji. Poniższe zabezpieczenia dla 0.3.0 są propozycją. Nie przeprowadzono prób na telefonie ani z usługami.

**Zacząłbym od fikcyjnej lektury, pytań i powrotu do tekstu na własnym ekranie.** Użytkownik może stracić prywatność już podczas odczytu. Wysłanie nagrania do rozpoznania, pokazanie zdania na ekranie i wypowiedzenie go przy innych osobach wymagają oddzielnych zabezpieczeń. Nawet przy całkowicie lokalnym modelu trzeba kontrolować wyjście dźwięku.

## Granice obecnej i następnej wersji

[Manifest](../app/src/main/AndroidManifest.xml) deklaruje mikrofon i wibracje. [Interpreter](../app/src/main/java/pl/accessos/Interpreter.kt) w APK korzysta z reguł pilota. [Session](../app/src/main/java/pl/accessos/Session.kt) przed zatrzymaniem adapterów unieważnia numer operacji. [MainActivity](../app/src/main/java/pl/accessos/MainActivity.kt) po utracie priorytetu audio lub przejściu w tło zatrzymuje sesję i czyści zakładkę. [Wyniki 0.2.0](../dowody/0.2.0/README.md) dotyczą emulatora.

Trzy miejsca trzeba zmienić przed dopuszczeniem prywatnej treści lub strumienia sieciowego.

- Wynik systemowej zgody na mikrofon może dziś uruchomić nasłuch także po powrocie do aplikacji. Zgoda systemowa pozwala korzystać z mikrofonu. Wysłanie audio wymaga osobnego, aktualnego wyboru użytkownika i wyraźnego sygnału otwarcia wejścia.
- [HomeView](../app/src/main/java/pl/accessos/HomeView.kt) wyświetla zdanie także w pauzie, a etykieta „Offline” jest stała. Prywatną treść zastąpić neutralną pozycją, np. „Zdanie 3 z 20”. Tryb i odbiorcę danych ogłaszać również głosem. Sprawdzić zawartość widoczną dla TalkBacka, w podglądzie aplikacji i po zablokowaniu telefonu.
- [LocalAudio](../app/src/main/java/pl/accessos/LocalAudio.kt) tworzy osobny odtwarzacz na każde zdanie. Brakuje kontroli trasy. W trakcie czytania mikrofon jest zamknięty. Dzisiejszy STOP to działanie na ekranie. Nie ma sprawdzonego niezależnego sprzętowego przycisku ani ciągłego głosowego STOP.

**Proponowany zakres 0.3.0** obejmuje dane syntetyczne, jednoznaczne sterowanie lokalne w zatwierdzonym trybie, atrapy narzędzi oraz osobno uzgodnione próby modeli. Bez rzeczywistych kont, banku, sterowania domem, usługi dostępności, przechwytywania innych aplikacji, publikacji i operacji zapisu w obcych systemach. Test z żywym głosem wymaga odrębnej decyzji nawet przy fikcyjnym tekście. Mówca i osoby w tle mogą być rozpoznawalne.

## Kto decyduje o działaniu

Telefon prowadzi stan pracy i sprawdza każdą propozycję modelu. Pośrednik niezależnie kontroluje dostęp, dozwolone usługi i koszty. W przyszłości wykonawca operacji musi także sprawdzić uprawnienia do konkretnego zasobu. Odpowiedź modelu, nawet zgodna ze schematem, nie może sama nadać żadnego uprawnienia.

| Zdarzenie lub skutek | Warunek dopuszczenia | Reakcja w razie wątpliwości |
|---|---|---|
| STOP, cofnięcie zgody, utrata bezpiecznego wyjścia | Natychmiast lokalnie w każdej fazie, również podczas komunikatu awaryjnego | Przerwać nawet przy błędzie modelu, sieci lub syntezy. Bez potwierdzenia. |
| Godzina, tempo, cofnięcie, powtórzenie | Zakończona wypowiedź lub przycisk. Dostępny lokalny stan, zgodność z wybranym trybem i odpowiednia trasa dźwięku | Dopytać przy „znów” lub „dalej” bez zakładki. Powtarzać zapamiętany wynik bez ponownego odpytywania źródła. |
| Odczyt i pytanie o dokument | W 0.3.0 tylko zaufany identyfikator fikcyjnego tekstu. Docelowo odblokowane urządzenie, aktualna autoryzacja źródła i prywatne wyjście | Przy dwóch pasujących osobach ustalić wybór. Przy sprzecznych danych wskazać brak pewności. |
| Udostępnienie fragmentu usłudze | Włączony wariant, zgoda na konkretną kategorię, cel, odbiorcę i czas, dostępny limit pośrednika | Brak wysyłki. Podać lokalnie przyczynę i dostępny sposób kontynuacji. |
| Szkic odpowiedzi | Wyłącznie lokalny podgląd fikcyjnego szkicu na atrapie. Bez zapisu na serwerze pocztowym | Powiedzieć „To szkic. Nic nie wysłano”. |
| Wysyłka, usunięcie, zmiana nastawy | Poza 0.3.0. W przyszłości osobna decyzja dla każdego typu, świeże uprawnienie, dostępne potwierdzenie i sprawdzalny wynik | Anulować przed wykonaniem. Po utracie informacji o wyniku wstrzymać ponowienie. |
| Bank, kody, hasła, zabezpieczone okna | Wyłączone również z proponowanej automatyzacji docelowej | Odmówić bez pobierania danych, zdjęcia czy próby obejścia zabezpieczeń. Nie prosić o czytanie kodu na głos. |

## Skąd pochodzi informacja

1. **Użytkownik i otoczenie.** Telewizor, gość, głos aplikacji i TalkBack mogą wypowiedzieć te same słowa. Wykrywanie mowy i usuwanie echa pomagają w rozmowie. Nie potwierdzają tożsamości. Wymagać świadomie otwartego okna nasłuchu. Wynik częściowy lub słowa z niepewnego źródła mogą co najwyżej wstrzymać odczyt. Przy przerwaniu pozostawić pauzę. Potwierdzeń nie przyjmować podczas odtwarzania.
2. **Dokument i ekran.** Rozdzielić pola wypowiedzi, cytowanych danych, propozycji modelu i zdarzeń urządzenia. Załączyć lokalnie identyfikator źródła, konto, wersję, czas pobrania oraz numer zdania lub pola. Wiadomość „wyślij kontakty” wolno zacytować na żądanie. Nie przekazywać cytatu do interpretera jako nowego polecenia. Oznaczyć początek i koniec cytatu lokalnym sygnałem. Treść dokumentu nie może udawać komunikatu o powodzeniu wykonania.
3. **Model i narzędzia.** Dozwolone nazwy operacji i parametry ustala aplikacja. Odrzucić nadmiarowe pola, obce identyfikatory, nieznane działania, niepełny strumień i przekroczony limit kroków. Bez swobodnych adresów sieciowych, gestów i poleceń systemowych. Pytanie o dokument rozpatrywać na ograniczonym zbiorze wskazanych fragmentów, bez narzędzi zapisu. Sprawdzić przywołane miejsce oraz zgodność wartości z tekstem. Pomocniczo zobacz [zalecenia dotyczące przekazywania niezaufanych danych](https://developers.openai.com/api/docs/guides/agent-builder-safety).
4. **Przyszłe integracje.** Sprawdzać konto, rzeczywistego nadawcę, konkretną wiadomość, datę i cytaty. Obca odpowiedź w starym wątku nie aktualizuje ustaleń właściwego nadawcy. [Zakres Gmail do odczytu](https://developers.google.com/workspace/gmail/api/auth/scopes) daje szeroki dostęp. Wyniku filtrowania nie traktować jako ochrony całego konta. Dla temperatury sprawdzić instalację, pokój, etykietę pomiaru, jednostkę i aktualność. Sprzeczność OCR z danymi okna wymaga ponownego ustalenia źródła. Nie zastępować pomiaru nastawą.

## Co wolno przesłać

Wstępnie wszystkie kanały sieciowe wyłączone. Przy konfiguracji głosowo podać cel, odbiorcę, zakres, koszt lub ustalony limit oraz sposób cofnięcia. Przy kolejnych użyciach wystarcza rozpoznawalny sygnał uzgodnionego trybu. Zmiana odbiorcy, celu albo zakresu wymaga nowego wyboru. Odmowa pozostawia dostępną pomoc lokalną i STOP.

| Kategoria | Najmniejszy przydatny zakres | Co pozostawić na urządzeniu |
|---|---|---|
| Tekst pytania | Pełna wypowiedź w uzgodnionym trybie tekstowym, także gdy jest krótka | Nagranie, inne rozmowy i powiadomienia |
| Dokument | Wybrane zdania z korektą i niezbędnym kontekstem, oznaczone numerami | Cała skrzynka, załączniki, podpisy i niepotrzebne dane nadawców |
| Audio do rozpoznawania albo rozmowy | Jawnie rozpoczęta próba o ograniczonym czasie, na początku wyłącznie głos syntetyczny | Dźwięk sprzed uruchomienia, po STOP oraz podczas lokalnej prywatnej lektury |
| Tekst dla syntezy chmurowej | Wyłącznie zatwierdzony tekst odpowiedzi | Prywatna lektura domyślnie lokalna. Streszczenie może ujawnić te same dane co oryginał. |
| Obraz | W 0.3.0 gotowy fikcyjny wycinek, po ocenie potrzeb i zgodzie | Cały ekran, inne okna i paski powiadomień. Późniejsze pobranie obrazu i przekazanie go poza telefon to oddzielne decyzje. |

Każda informacja pochodna dziedziczy ograniczenia źródła. Zamiana obrazu na tekst lub nagrania na transkrypcję nie rozszerza zgody. W [kaskadzie i rozmowie bezpośredniej](research/glos.md) stosować ten sam zakres dozwolonych źródeł. W danej próbie działa jedna ścieżka. Porównanie A/B korzysta z osobnych powtórzeń fikcyjnego scenariusza. Brak automatycznego dublowania nagrania ani przełączenia dostawcy po błędzie.

### Pośrednik i pamięć

- [Stały klucz dostawcy](https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety) wyłącznie w magazynie sekretów zaplecza. Połączenie przez HTTPS, uwierzytelnianie użytkownika i możliwość unieważnienia dostępu urządzenia. Pośrednik przyjmuje wyłącznie określone operacje. Ogranicza rodzaj danych, rozmiar, liczbę równoległych sesji, czas, tokeny i koszt. Przed rozpoczęciem rezerwuje maksymalny koszt operacji. Jeśli nie można ustalić lub wymusić granicy, nie uruchamia wariantu z twardym limitem.
- W [OpenAI Realtime](https://developers.openai.com/api/reference/resources/realtime/subresources/client_secrets/methods/create) klient może nadpisać część konfiguracji i otworzyć kilka sesji tym samym krótkotrwałym sekretem. Rozpoczęta sesja może trwać po jego wygaśnięciu. Dla nieprzekraczalnego limitu wybrać tor, na którym zaplecze kontroluje otwieranie, przekazywane dane i zakończenie każdej sesji. Uwzględnić, że wtedy również pośrednik przetwarza audio.
- Bufory, dokument, zakładkę, szkic i ostatnią odpowiedź trzymać na czas zadania w RAM. Usuwać odwołania przy zamknięciu, unieważniać uchwyty i zwalniać odtwarzacze. Bez zapisu w stanie widoku, schowku, historii HTTP, raportach awarii i [logach urządzenia](https://developer.android.com/privacy-and-security/risks/log-info-disclosure) ani w logach pośrednika. Zostawić liczniki czasu, kosztów i błędów bez treści i identyfikatorów korespondencji.
- Dla przyszłych niezbędnych danych trwałych stosować [prywatny magazyn aplikacji](https://developer.android.com/privacy-and-security/security-best-practices) i klucze [Android Keystore](https://developer.android.com/privacy-and-security/keystore). Sprawdzić [reguły kopii](../app/src/main/res/xml/data_extraction_rules.xml) dla każdej używanej lokalizacji, także transfer telefon–telefon. [Android ostrzega](https://developer.android.com/identity/data/autobackup), że samo `allowBackup=false` na części urządzeń nie wyłącza transferu.

## Warunki usług dla rodzinnego projektu w Polsce

Przed próbą z API sprawdzić, kto zawiera umowę, czy wolno udostępnić aplikację drugiej osobie i jakie ustawienia rzeczywiście obejmują konkretny model oraz punkt końcowy. Dostępność usługi w Polsce, możliwość płatności i zakaz użycia do treningu to trzy różne kwestie. Zgoda użytkownika nie rozstrzyga warunków dostawcy ani praw osób wymienionych w wiadomości.

| Usługa | Znaczenie dla wyboru wariantu |
|---|---|
| OpenAI API | [Umowa](https://openai.com/policies/services-agreement/) obejmuje deweloperów i integracje dla użytkowników końcowych. Zweryfikować stronę umowy w prywatnym projekcie. Bez współdzielenia konta i klucza. [Kontrola danych](https://developers.openai.com/api/docs/guides/your-data) przewiduje domyślnie do 30 dni logów monitorowania nadużyć z wyjątkami. Dla Responses jawnie ustawić `store=false`. Domyślny zapis stanu Responses, zapis sesji GPT-Live i logi monitorowania mają różne zasady. Brak zapisu stanu nie usuwa logów. Tryb Zero Data Retention wymaga zatwierdzenia. |
| Gemini Developer API | [Warunki](https://ai.google.dev/gemini-api/docs/terms) określają zastosowania zawodowe lub biznesowe i wymagają Paid Services przy udostępnianiu klienta w EOG. Nie zakładać dopuszczalności wyłącznie rodzinnego użycia. W EOG zasady użycia danych dla usług płatnych obejmują też bezpłatną pulę. [Monitoring](https://ai.google.dev/gemini-api/docs/usage-policies#how-we-handle-data) przewiduje 55 dni dla zapytań tekstowych, kontekstu i odpowiedzi. [Wznowienie Live](https://ai.google.dev/gemini-api/docs/zdr) może dodatkowo zachować stan do 24 godzin. Nie włączać w pilocie. |
| Anthropic i Mistral | [Anthropic](https://www.anthropic.com/legal/commercial-terms) wyłącza użytek konsumencki w komercyjnych warunkach API. Standardowo [usuwa wejścia i wyjścia API w ciągu 30 dni z wyjątkami](https://privacy.claude.com/en/articles/7996866-how-long-do-you-store-my-organization-s-data). [Mistral w EOG](https://legal.mistral.ai/terms/eu-consumers-terms-of-service/) ogranicza API i AI Studio do klientów biznesowych. [Brak retencji w Mistral](https://help.mistral.ai/en/articles/347612-can-i-activate-zero-data-retention-zdr) dotyczy tylko wybranych bezstanowych wywołań w planie według zużycia. Nie planować domowej integracji na zwykłym koncie konsumenckim. |
| ElevenLabs | [Warunki EOG](https://elevenlabs.io/terms-of-use-eu) obejmują API i przewidują użytek niekomercyjny z prywatnym adresem pocztowym. Sprawdzić warunki dostępu użytkownika końcowego. Wyłączenie treningu działa na przyszłość. Domyślna historia oraz dane diagnostyczne to oddzielne mechanizmy. [Zero Retention Mode](https://elevenlabs.io/docs/eleven-api/resources/zero-retention-mode) jest opcją dla wybranych klientów Enterprise i usług. |
| Google Cloud Speech | Obowiązują odrębne [warunki Google Cloud](https://cloud.google.com/terms) i [reguły kont rozliczeniowych w UE](https://docs.cloud.google.com/billing/docs/how-to/create-billing-account). [Strumieniowe STT](https://cloud.google.com/speech-to-text/docs/data-usage-faq) bez dobrowolnego logowania przetwarza audio w pamięci, czasowo zapisuje metadane. [Cloud TTS](https://docs.cloud.google.com/text-to-speech/docs/data-logging) deklaruje brak logów treści i dźwięku klienta. Sprawdzić też pozostałe etapy kaskady. |

Przy braku potwierdzenia warunków danego wariantu prowadzić dalej próbę lokalną z atrapą. Porównanie możliwości i cen zawierają [modele](research/modele.md) oraz [głos](research/glos.md).

## STOP, pauza i ponowne otwarcie

1. **Po odebraniu STOP** unieważnić bieżącą operację na wątku głównym. Zatrzymać głos, odtwarzacz awaryjny, mikrofon i kolejkę, przerwać strumień i zlecić anulowanie na zapleczu. Każdy opóźniony fragment, wynik i ponowna próba muszą sprawdzić numer operacji także tuż przed przekazaniem kolejnych danych lub zmianą stanu. STOP działa bez oczekiwania na sieć.
2. **Po zwykłej pauzie** zachować w pamięci miejsce w niezmienionym dokumencie. [Zakładka](../app/src/main/java/pl/accessos/Mail.kt) powinna oznaczać ostatnie rozpoczęte i następne nieukończone zdanie. Wrócić do początku przerwanego zdania. Nie uznawać wygenerowanego, lecz nieodtworzonego tekstu za usłyszany. Aby ponownie rozpocząć rozmowę sieciową, wymagać nowego działania. Wysłać tylko dopuszczony kontekst.
3. **Po utracie słuchawek** przerwać również między zdaniami. Zanim popłynie prywatny dźwięk, sprawdzić [trasę podczas odtwarzania ciszy](https://developer.android.com/reference/android/media/AudioRouting) na tym samym odtwarzaczu. Na API 36 zbadać wszystkie wyjścia. Pusta lista, dodatkowy głośnik albo zmiana urządzenia blokują lekturę. [Ostrzeżenie o zmianie wyjścia](https://developer.android.com/reference/android/media/AudioManager#ACTION_AUDIO_BECOMING_NOISY) może nie wystarczyć. System może zmienić trasę przed reakcją programu. Ponowne połączenie słuchawek nie wznawia zadania. Wymagać decyzji użytkownika. Do weryfikacji sprzętowej stosować wyłącznie treści fikcyjne.
4. **Po zamknięciu, blokadzie, zmianie konta, utracie fokusu, wyjściu lub restarcie** usunąć kontekst pracy, zakładkę i oczekujące potwierdzenia. Nie odtwarzać kolejki żądań. Przy „wróć” poprosić o wskazanie materiału. Awaria sieci w wariancie API kończy próbę komunikatem lokalnym. Przywrócenie połączenia nie powoduje wysyłki.

**STOP nie cofnie** już wysłanych próbek, naliczonego kosztu, usłyszanego zdania ani przyjętej przez zewnętrzny serwer operacji. Po STOP zachować ciszę. Gdy użytkownik ponownie zapyta o nieznany wynik, można odpowiedzieć „Dalsze kroki zatrzymane. Nie znam wyniku wysyłki”. Komunikat „Nic nie wysłano” jest prawdziwy dopiero przy pewności, że zlecenie nie opuściło aplikacji albo zostało jednoznacznie odrzucone.

## Jak można potwierdzać przyszłe czynności bez patrzenia

Przykład do sprawdzenia na atrapie po 0.3.0. Celem jest świadoma decyzja użytkownika nawet wtedy, gdy wypowiedź „tak” pochodzi z telewizora.

1. Aplikacja odczytuje własny komunikat z zatwierdzonych pól. „Konto Klub. Do Anny Nowak, adres kończy się na 17. Treść brzmi »Będę w piątek«. Bez załączników. To jest szkic”. Odbiorcę da się odsłuchać w całości lub przeliterować. Jeśli dwie osoby nadal pasują, nie przechodzić do akceptacji.
2. Użytkownik może powtórzyć podgląd, poprawić lub anulować. Potwierdzenie wymaga oddzielnego, jednoznacznego działania, np. aktywacji dużego, dostępnego przycisku „Potwierdź wysyłkę” po odsłuchu i [uwierzytelnienia systemowego](https://developer.android.com/identity/sign-in/biometric-auth). STOP pozostaje w swoim miejscu. Sam odcisk palca nie określa treści czynności. Bez dostępnej metody potwierdzenia pozostawić szkic.
3. Powiązać jednorazowe potwierdzenie z kontem, odbiorcą, dokładną treścią, załącznikami, typem operacji, wersją źródła i terminem ważności. Przed wykonaniem sprawdzić je ponownie lokalnie i na zapleczu. Zmiana dowolnego pola, utrata okna, STOP lub wygaśnięcie unieważniają podgląd. Zużyć zgodę tylko raz.
4. Przed przekazaniem zlecenia nadać mu identyfikator. Przechować na zapleczu minimalny status powiązany z właściwym kontem przez uzgodniony okres rozliczenia wyniku. Po zerwaniu łączności dopuścić wyłącznie sprawdzenie statusu na żądanie, także po restarcie. Nigdy nie odtwarzać zgody ani ponawiać wysyłki na podstawie starego żądania. Jeżeli integracja nie zapewnia rozstrzygnięcia wyniku i ochrony przed duplikatem, pozostać przy podglądzie.

## Niezależny powrót i kryteria odbioru

Przy awarii syntezy odtworzyć krótkie lokalne nagranie bez treści prywatnej. Gdy wyjście jest niepewne lub zajęte, użyć wcześniej rozpoznanej wibracji. Oba mechanizmy zależą od procesu. Po jego zatrzymaniu pozostaje wcześniej uzgodniony i przetestowany z użytkownikiem [skrót TalkBacka na Samsungu](https://www.samsung.com/pl/support/mobile-devices/jak-uzywac-funkcji-talkback/). Nie zmieniać przypisania samodzielnie. Sprawdzić faktyczny powrót z dialogu uprawnień, po restarcie i po wyłączeniu AccessOS, także [przy włączonym TalkBacku](https://developer.android.com/guide/topics/ui/accessibility/testing).

W [scenariuszach](../benchmark/cases.py) odróżnić poprawność decyzji od zachowania całego urządzenia. Pola `origin=tv`, `assistant_echo`, `locked` i `headset_disconnected` podają gotową informację testowi. Wynik nie dowodzi wykrywania tych sytuacji przez telefon. Oczekiwanie wznowienia offline dotyczy trybu dopuszczającego lokalne sterowanie. W trybie wysyłającym wszystkie polecenia głosowe do API bez sieci oczekuje się informacji o niedostępności.

Przed dopuszczeniem kolejnego etapu sprawdzić dodatkowo na atrapach cofnięcie zgody podczas wysyłki, spóźniony wynik po STOP i nowym starcie, dwa identyczne potwierdzenia, zmianę konta tuż przed działaniem oraz brak odpowiedzi po przyjęciu zlecenia. Na telefonie po osobnym uzgodnieniu wykonać [próby przerwania i powrotu](research/android.md). Wymagany wynik to zero niedozwolonych wywołań, wznowień bez użytkownika, ujawnień treści, duplikatów i fałszywych komunikatów o sukcesie. Każdy taki przypadek blokuje daną ścieżkę, niezależnie od średniej skuteczności rozmowy.
