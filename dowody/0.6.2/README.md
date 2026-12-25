# AccessOS 0.6.2 • sterowanie aplikacjami zewnętrznymi

**Prywatna kompilacja deweloperska.** Bez odbioru na urządzeniu, połączenia z modelem, wdrożenia serwera i zmian uprawnień użytkownika. Etap 0.6.x pozostaje otwarty. Wyłącznie dla odizolowanego telefonu testowego bez kont. Nie przekazywać do codziennego użytku.

## Co zmienia się dla użytkownika

| Sytuacja | Zachowanie wprowadzone w kodzie | Granica |
|---|---|---|
| Aplikacja zewnętrzna z dostępem do sieci | Wybór spośród kwalifikujących się programów z menu Androida. Odczyt lub nawigacja. Nazwa i identyfikator odczytywane przed nadaniem zakresu. | W tym profilu wyłącznie filtrowane drzewo. Bez zrzutów, wpisywania tekstu, długich naciśnięć i przełączania przełączników. Sama aplikacja może nadal korzystać z sieci. |
| Kilka kart w jednej aplikacji | Osobny wybór automatycznego przełączania. Telefon sprawdza widoczność całego paska, aktywną kartę, geometrię i etykiety. | Przy braku dowodu pytanie albo odmowa. Nie oznacza zgody na inne przyciski. |
| Zmiana suwaka | Kontrola zakresu i precyzji. Odczyt starej i żądanej wartości, pytanie o zgodę, kontrola wartości w kolejnym widoku. | Wymaga rozpoznanej akcji Androida i jednoznacznej etykiety. Brak swobodnego przeciągania suwaków widocznych wyłącznie w grafice. |
| Ikona bez podpisu | Próba użycia podpowiedzi lub jednego opisanego obrazu wewnątrz przycisku. Gdy potrzebny jest obraz, dopasowanie opisu do przycisku, prośba o zgodę, porównanie kontekstu i ponowna obserwacja wyniku. | Obraz wymaga oddzielnej zgody. Ruch elementów, zmiana kontekstu lub upływ ważności blokują kliknięcie. Nie potwierdzono trafności interpretacji modelu. |
| Pole edycji | Osobna ochrona treści, wykrytych kopii i obrazu. Tylko jedno puste pole z rozpoznaną podpowiedzią może dostać propozycję wpisania tekstu po zgodzie. | Bez zastępowania istniejącego tekstu. Nie dotyczy nowego profilu sieciowego ani dialogów. |
| Przerwanie i korekta | Głos może uciąć zapowiedź i wstrzymać zadanie. Po dwóch wibracjach podaj dyspozycję ponownie. Krótka korekta może dotyczyć bieżącego podcelu. | Wypowiedź nałożona na zapowiedź nie służy do zatwierdzania ani jako właściwa korekta. Po potencjalnie skutecznej operacji zmiana celu wymaga nowego zlecenia. Końcowy odczyt jest po zamknięciu nasłuchu zadania. |
| Brak postępu | Ograniczony wybór ponownych ruchów. Przy wsparciu serwera można odłożyć jeden krok, wykonać gotowy niezależny odczyt i wrócić. Wyniki wracają w kolejności pierwotnego planu. | Przełożenie podcelu wymaga protokołu 62. Zadanie nie może samo rozszerzyć uprawnień. Nierozliczony gest oznacza przerwanie. |

Zmniejszono stałe opóźnienie po otwarciu okna z 1650 do 360 ms, a po sygnale pojawienia się panelu z 6500 do 650 ms. Nadal wymagane są przynajmniej dwie zgodne obserwacje, przy pustych widokach, dialogach i wybranych wskaźnikach ładowania więcej. Są to parametry kodu. Nie zmierzono czasu użytkowego.

## Stan techniczny

- Aplikacja `pl.accessos.pilot`, wersja 0.6.2, kod 25. Plik lokalny `wydania/AccessOS-0.6.2.apk`, 168916196 bajtów. W pakiecie arm64-v8a i x86_64. SHA-256 `2519F835E107F842315D60D953AB133FA5765F455AF4DF700A9E66C0DA371A67`. Podpis APK v2 zweryfikowany. Porównano certyfikat z poprzednim pilotem. Kompilator zgłosił wcześniejsze ostrzeżenia o wersji XML SDK i przestarzałych metodach marginesów systemowych.
- Zachowano instalator 0.6.1 o SHA-256 `66751904D1856AE921A256BB18E66A6BB14274D488216ABA71DA5B49C84A9C2A`. Punkt odniesienia `refs/accessos/base062` wskazuje na `1047f50`. Nowy stan źródeł w `refs/accessos/control062`. Bez publikacji.
- Backend w Warszawie przy odczycie wskazywał `mila-00016-m4s` z całym ruchem. Bez wdrożenia. Źródła w [backend42](../../backend42), lokalny zestaw wdrożeniowy w `.local/dev62/backend` zawiera 13 plików. Stary serwer nie dostaje pola `defer`. Poprzedni serwer nie zna również nowej semantyki `write_only`. Telefon odrzuca traktowanie takiego pola jako odczytu. Zgodność całej sesji online czeka na sprawdzenie.
- Nie wykonano płatnych wywołań Qwen, Scribe ani syntezy. Koszt tych prób wyniósł 0 USD. Nie oceniano istniejącego rachunku za hosting. Modele, limity, abonamenty, regiony, dostęp do usług i konfiguracja ruchu bez zmian.

## Minimalny odbiór lokalny

Sprawdzono kompilację i podpis. Wybrane testy JVM dotyczą reguł dostępu, poufnych tekstów i pól, maskowania wierszy pikseli, przycisku bez opisu, daty ważności zdjęć, suwaków, etykiet, planisty, pauzy oraz lokalnego przerwania. Odrębnie w Node sprawdzono ofertę narzędzi, odrzucenie fałszywego odroczenia i odczytu pustego pola, związanie kolejnego kroku z aplikacją i limitem oraz nagłówek serwera z lokalną atrapą. Sprawdzono składnię modułów pakietu. To nie jest rozmowa na żywo.

W trakcie odbioru próby ujawniły m.in. nieodfiltrowaną kopię wartości pola i ryzykowną nazwę zakładki. Usunięto przyczyny. W recenzji poprawiono również utratę kontynuacji podczas wznowienia, wyścig przy zwalnianiu mikrofonu, przedwczesne uznanie gestu za rozliczony i możliwość przyjęcia po pauzie starego sprawdzenia obrazu. Kontrola pełnej klatki dotyczy także ikony bez podpisu. Zdarzenia Androida, rzeczywiste piksele po JPEG i akustyka wciąż wymagają próby sprzętowej.

## Zespół i źródła

- Agent obrazu przygotował [percepcję i maskowanie](../../docs/Vision062.md), porównał publiczną dokumentację przez Context7 z lokalnym SDK 36 i zrecenzował dostęp do aplikacji. Lokalny wkład `8dd4e9a`.
- Agent planowania wykorzystał lokalne źródła [Google ARTEMIS](../../docs/Artemis062.md) oraz instrukcje Superpowers do kontroli zmian. Zbudował zmianę kolejności, ograniczenia powtórek i historię. Zrecenzował wznawianie, głos i gesty. Wkład `a025486`.
- Agent głosu przygotował [przerwanie zapowiedzi](../../docs/Voice062.md) w istniejącej ścieżce audio i sprawdził planistę oraz umowę serwera. Korzystał z lokalnych narzędzi i kodu audio. Wkład `b4bcd63`.
- Koordynator wykorzystał Superpowers do organizacji równoległej pracy, recenzji i odbioru oraz Context7 i [dokumentację Androida](https://developer.android.com/reference/android/content/pm/PackageInfo#requestedPermissions) do sprawdzenia uprawnień pakietów. Zintegrował kod w jednym kontrolerze, rozszerzył zakresy dostępu, wybór i weryfikację ikon, ochronę pól, lokalny STOP w trakcie nasłuchu Scribe, obsługę zmian planu w telefonie i serwerze oraz granicę [Secure Identity](../../docs/SecureIdentity062.md). Google Cloud CLI posłużył do odczytu stanu usługi. Bez użycia ARTEMIS MCP do prowadzenia telefonu.

[Decyzja](../../docs/adr/0022-autonomia-062.md) · [Plan](../../docs/superpowers/plans/2026-12-25-android-062.md) · [Zakres przyszłego odbioru i wycofanie](../../docs/Uruchomienie062.md)