# AccessOS 0.7.1 · Advanced Agent Orchestration

Lokalny pilot infrastruktury. Podpisano aplikację i przygotowano źródła serwera. Nie zmieniono działającej usługi. Do korzystania z nowych funkcji potrzebny będzie zgodny serwer, ponowne parowanie i zgoda. Obsługa głosowa i urządzenie pozostają do odbioru.

## Co zmienia się dla użytkownika

Przy pytaniu o zajętą część pamięci telefonu model może zlecić pomiar i obliczenie udziału procentowego. Telefon wypowiada wynik lokalnie. Jeśli nie uda się uzyskać zajętego miejsca bezpośrednio, model może zaproponować obliczenie go z pojemności i wolnego miejsca. Android przyjmie tę zmianę tylko w granicach pierwotnego zadania. To przykład działania narzędzi. Wybór metody zależy od przyszłej decyzji modelu w rozmowie.

- [Odczyty zależne](../../docs/Flow071.md) obejmują 1–6 kroków, maksymalnie cztery wyniki i jedną korektę. Tylko lokalne pomiary miejsca i baterii oraz pięć operacji matematycznych. Zakończenie, niepełny wynik, brak potwierdzenia, utrata ważności i STOP mają odrębne ścieżki. Limit 30 sekund na wykonanie planu lokalnego razem z oczekiwaniem na korektę. Dotychczasowy mechanizm niezależnych odczytów i sterowanie aplikacjami pozostają osobnymi narzędziami tego samego zadania.
- [Powrót do tematu](../../docs/Topics071.md) pozwala modelowi powiązać odpowiedź z faktycznie wybraną wypowiedzią i oznaczyć korektę. W historii pozostaje tylko odtworzona odpowiedź dopuszczona do zapamiętania. Jedno doprecyzowanie nie jest autoryzacją. Nie przechowujemy pytań i prywatnych wyników z tej ścieżki po sesji.
- [Rozliczanie](../../docs/Budget071.md) odróżnia nowe zadanie, kontynuację, decyzję ekranową i dodatkową ocenę. Advanced pozostaje wyłączony. W przyszłości można go dopuścić na różnych krokach w jednym budżecie. Kolejna decyzja może wrócić do Fast. Profil modelu jest odrębny od Flash i Pro.
- [Źródła informacji](../../app/src/main/java/pl/accessos/Evidence71.kt) mają ograniczenie przeznaczenia i czasu. Tylko zaufany lokalny pomiar zasila obliczenia. Wiedza pomocnicza ma osobny kontrakt. Brak podłączenia internetu, dokumentów, MCP oraz trwałej pamięci do tej ścieżki.

## Zgodność i prywatność

Przy aktualizacji starszy zapisany profil zachowuje dotychczasowe warunki. Nowy zakres danych pokazuje [ekran połączenia](../../app/src/main/java/pl/accessos/MilaSetupActivity.kt). Przełączenie samego rozpoznawania mowy nie włącza 71. Aplikacja używa istniejącej trasy rozmowy. Rozszerzenie wymaga dotychczasowego protokołu 70, nagłówka `X-Mila-Orchestration: 71`, odpowiedzi zgodnego serwera z trwałym licznikiem i zadania z pełnego widoku rozmowy. Starsze połączenie nie przyjmuje nowych ramek. Nie dodano połączeń z kolejnym dostawcą.

Telefon przekazuje indeksy dostępnych tur, rodzaj związku, a przy kontynuacji pierwotny cel, ofertę narzędzi oraz poprzednie pytanie i odpowiedź lub poprzedni plan i oznaczenia błędów. Wartości pomiarów nie są argumentami kontynuacji, historii ani syntezy zdalnej. Przy odczycie wyników 71 używany jest głos lokalny. Dźwięk mikrofonu przy aktywnej zgodzie na Scribe nadal podlega dotychczasowym warunkom. Nie dyktować sekretów. Ochrona tekstowa jest heurystyczna.

Po utracie aktywności, STOP lub wygaśnięciu użytkownik powinien zacząć nową prośbę. Nieudana próba poprawki nie ponawia zakończonych odczytów. Przy błędnym planie telefon może podać tylko znane, nadal ważne wyniki.

## Dowody lokalne

| Obszar | Co sprawdzono | Ograniczenie |
| --- | --- | --- |
| [Lokalne HTTP](../../backend42/runtime70.test.mjs) | Jedno zadanie, jedno doprecyzowanie, obliczenie i jedna alternatywa po niedostępnym pomiarze. Zmienione pytanie i powtórzenie zostały odrzucone przed kolejnym wywołaniem adaptera. Osobno sprawdzono powiązanie z wybraną turą. | Podstawione odpowiedzi dostawcy i dane syntetyczne. Bez żywego Qwena. |
| [Telefon](../../app/src/test/java/pl/accessos/Evidence71Test.kt) | Ze sztucznych danych 12 jednostek pojemności i 3 wolnych powstał po korekcie wynik 75 procent. Pojemność odczytano raz. Po STOP wynik nie jest dostępny. | Lokalna próba obliczeń i tekstu do wypowiedzenia. Bez rzeczywistej pamięci telefonu lub dźwięku. |
| [Budżet](../../backend42/budget71.test.mjs) | Limit wspólny dla bezpośredniego wyboru i drugiej oceny, zachowanie po restarcie i zmianie miesiąca, zakaz zmiany celu, narzędzi, ekranu i powtórzenia kontynuacji. | Lokalny magazyn testowy. Bez modyfikacji liczników w chmurze. |
| [Historia](../../app/src/test/java/pl/accessos/Topics71Test.kt) | Zmiana numeracji, poprawka, usunięcie wypowiedzi z wyboru, przerwanie i jednorazowe wykorzystanie pytania. | Bez oceny, którą relację wybrałby model w naturalnej rozmowie. |
| Kompilacja | Podpisany pilot, kompilacja kodu prób urządzeniowych, kontrola źródeł Node i zgodności paczki z Dockerfile. | Bez uruchomienia kontenera, serwera Google, emulatora, Samsunga i TalkBacka. |

Końcowa kontrola objęła 73 przypadki JVM z siedmiu klas oraz 193 przypadki w siedmiu plikach Node, w tym istniejące kontrole kontraktu. Bez błędów i pominięć w tych zestawach. Nie jest to pełna regresja produktu. Wyniki lokalne w `.local/dev71/integrated.txt`, `.local/dev71/contract.txt` i `.local/dev71/pilot.log`.

W recenzji poprawiono między innymi wskazanie znacznika technicznego zamiast rozmowy, ryzyko pytania o dane uwierzytelniające i błędne utożsamienie błędu pamięci z zerem wolnego miejsca. Wcześniejsza walidacja odrzucała także neutralne pytanie o rodzaj pamięci. Skorygowano kontrolę tekstu odpowiedzi i zachowano ochronę przed fałszywą deklaracją stanu urządzenia. Pierwsza kompilacja w osobnym katalogu agenta nie miała lokalnych zasobów mowy. Kompilację zintegrowaną wykonano w głównym katalogu z istniejącymi zasobami.

## Artefakty i wycofanie

| Lokalny plik poza historią źródeł | SHA-256 |
| --- | --- |
| `wydania/AccessOS-0.7.1.apk` · `pl.accessos.pilot`, wersja 28, ten sam certyfikat co 0.7.0 | `6C00B29E3159FAF41D8AB60361C785B005C4062B7B818B3DB408FEB8E29AE2FA` |
| `.local/dev71/AccessOS-0.7.1-backend.zip` · 17 plików z listy budowy | `50888D292E73DA358DA2DF7F4D6CFC8707C537F14AC2425C1037D844A27AB1C4` |

Punkt powrotu do źródeł `refs/accessos/base071` wskazuje na `84f7247`. Wersja 0.7.1 ma osobny lokalny punkt `refs/accessos/control071`. Zachowano [APK 0.7.0 i paczkę serwera](../0.7.0/README.md). Do starszego APK użyć osobnego profilu, bez usuwania danych. Przy ewentualnym przyszłym wycofaniu zamknąć sesje, wyłączyć eskalację, pozwolić aktywnym zadaniom wygasnąć i zachować liczniki oraz nierozliczone rezerwacje. [Procedura poprzedniej wersji](../../docs/Uruchomienie070.md).

## Zespół i dalszy odbiór

Trzy osobne drzewa pracy. Agent grafu przygotował wykonanie i kontrolę zmian planu oraz sprawdził integrację Androida. Agent rozliczeń rozszerzył licznik i wybór profilu oraz ocenił kontekst i graf. Agent kontekstu zbudował relacje i obsługę oczekującej odpowiedzi oraz zrecenzował serwer. Koordynator połączył protokół, ofertę, źródła pomiarów, ochronę danych, rozmowę i odtwarzanie, poprawił problemy z recenzji i przygotował wydanie. Organizacja prac i recenzji korzystała z lokalnych instrukcji projektu oraz Superpowers. Narzędzia wykonawcze obejmowały Git, Gradle, Kotlin, Node i Android SDK. Bez płatnych wywołań AI, STT lub TTS, wdrożenia i publikacji.

[Plan](../../docs/superpowers/plans/2026-12-25-orchestration-071.md) · [Decyzja i odwołania do ARTEMIS](../../docs/adr/0025-orchestration-071.md) · [Mapa dalszych prac](../../ROADMAP.md). Kolejny etap może korzystać z określonych źródeł, wersji i czasu ważności. Trzeba jeszcze ocenić na urządzeniu dobór planu przez model, poprawność danych systemowych, powrót do wątku, reakcję na głosowy STOP i opóźnienie. Nie udostępniać jako gotowego produktu.
