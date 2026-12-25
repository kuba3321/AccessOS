# AccessOS 0.6.3 · infrastruktura autonomicznego sterowania

**Stan na 25 grudnia 2026** · Zintegrowany prywatny build Androida i lokalny pakiet serwera. Kończymy główne prace infrastrukturalne linii 0.6.x. Odbiór użytkowy pozostaje otwarty. Nie przeprowadzano prób urządzeń, nagrań, rozmów z chmurą ani porównań modeli. Nie przekazywać użytkownikowi docelowemu.

[Plan](../../docs/superpowers/plans/2026-12-25-android-063.md) · [Decyzja techniczna](../../docs/adr/0023-autonomia-063.md) · [Przyszły odbiór i wycofanie](../../docs/Uruchomienie063.md)

## Co zmienia się dla użytkownika

| Przebieg | Zaimplementowane zachowanie | Granica możliwości |
|---|---|---|
| Mila trafiła do złego widoku | Po przyjęciu ruchu i kolejnej obserwacji zapisuje połączenie w ramach podcelu. Wskazuje modelowi rozgałęzienie lub pominięte opcje i odrzuca podpowiedzi o nieudostępnionych elementach. | Powrót musi być dostępny i zweryfikowany kolejnym odczytem. Skuteczność decyzji modelu pozostaje otwarta. |
| Przerwa w dłuższym zadaniu | Utrzymuje kolejność podcelów, odroczenie i potwierdzone wyniki. Wymaga nowego odczytu dozwolonego okna. | Tylko ta sama aktywna sesja i jej budżet. STOP lub utrata procesu kończy pracę. |
| Poprawka podczas zapowiedzi postępu | Po osobnej zgodzie może przekazać modelowi stabilnie rozpoznany tekst, odczytać propozycję i poczekać na osobną prośbę o wznowienie. | Tylko przy nowym protokole i przed operacją o możliwych skutkach. Nie działa jako potwierdzenie. Przy konflikcie lub echu może być potrzebne powtórzenie po wibracjach. Przerwanie odczytu proponowanej zmiany zatrzymuje zadanie. |
| Wyszukiwanie i formularze | Rozpoznaje kontekst SearchView. Może wybrać jednoznaczne pole spośród kilku, zapytać o zgodę i wpisać fragment polecenia. Po odczycie prawdziwej wartości może przejść do następnego pola. | Zwykłe pola tekstowe i filtry, tylko dozwolona aplikacja bez internetu. Brak nadpisywania, automatycznego Enter, zatwierdzania formularzy i logowania. Filtrowanie zależy od aplikacji. |
| Ikony i suwaki | Ikona z jednoznacznym podpisem może opisać przycisk nadrzędny. Dla suwaka rysowanego przez aplikację telefon szuka jednego uchwytu, ustala tor i po zgodzie sprawdza jego przesunięcie. | Izolowany poziomy tor o wysokim kontraście. 1–99% długości od lewej. Zmiana wyglądu nie dowodzi wartości w jednostkach aplikacji. |
| Prosty wykres | Telefon porównuje wysokości 2–12 pionowych słupków, od lewej względem najwyższego. | Wymagana wspólna podstawa i podobna szerokość. Bez osi, legendy lub odgadywania jednostek. Samodzielny odczyt, nie dowód dla kolejnej czynności. |

## Ochrona i granice zaufania

- [Ochrona obrazu](../../docs/Vision063.md) obejmuje maskowanie wybranych wzorów i odrzucanie całych klatek przed wysyłką. [Mierzenie kształtów](../../app/src/main/java/pl/accessos/Shape63.kt) wykorzystuje ograniczony wycinek zamaskowanej klatki. Zmiana spoza kontrolki może zatrzymać wykonanie. Filtr jest heurystyką, nie rozpoznaje wszystkich sekretów.
- [Profil sieciowy](../../app/src/main/java/pl/accessos/Boundary63.kt) używa ograniczonego rzutu drzewa dostępności. Do dotychczasowego kanału trafiają dozwolone etykiety, stany i zgrubne położenia. Brak zdjęć, OCR z obrazu, gestów po współrzędnych i wpisywania tekstu w tym profilu. Pusta projekcja, rozpoznany WebView lub okno dialogowe blokują dalszą ofertę. Obecność uprawnienia INTERNET podlega sprawdzeniu także w historycznych aplikacjach systemowych. Zmieniona klasyfikacja może unieważnić wcześniejszą zgodę. To przygotowanie bezpiecznej ścieżki dla aplikacji z internetem. Pełne Computer Vision tych aplikacji pozostaje wyłączone.
- [Pola](../../app/src/main/java/pl/accessos/Fields63.kt) są dostępne do wpisywania wyłącznie po osobnej zgodzie na konkretną wartość. Model dostaje etykietę pustego pola. Wpis musi występować w poleceniu albo jego korekcie. Kontrola kolejnego wpisu obejmuje układ formularza i treść poprzedniego pola w RAM. Zmiana samego opisu nie potwierdza wpisania. Przesłonięcie edytora, gotowe obce wartości i zmiana okna mogą przerwać wypełnianie.
- [Secure Identity](../../app/src/main/java/pl/accessos/Boundary63.kt) ma lokalną granicę wywołania z pakietem, wersją i podpisem. Wykrycie chronionego widoku przerywa obserwację, zamyka wejście głosowe, unieważnia zgodę i kończy zadanie. Obecny adapter wyłącznie zwraca potrzebę ręcznej obsługi. Nie ma połączenia z kontem, przechowywania sekretów ani automatycznego wznowienia po logowaniu.
- [Głos](../../docs/Voice063.md) pozostawia nagranie zapowiedzi w telefonie. Dla zwykłej mowy z osobną zgodą przed rozpoczęciem transmisji do Scribe w trakcie sterowania dodano kontrolę okna. Wątek nagrywania czeka do 650 ms na decyzję telefonu, bez wstrzymywania interfejsu. To granica techniczna, nie zmierzona latencja. Przełączenie okna w trakcie trwającej transmisji lub niewykryte dane pozostają ryzykiem. Nigdy nie dyktować sekretów.
- [ARTEMIS i kontrakt App Learning](../../docs/Artemis063.md) wykorzystują lokalną historię i sprawdzanie punktu wznowienia. Interfejs na 0.8.x przyjmuje wyłącznie numery i typy ruchów oraz kandydatów. Nie daje uprawnień, nie przechowuje historii między zadaniami. Nie uruchomiono kompletnego ARTEMIS, ADB ani usługi Python.

## Co sprawdzono

1. Istniejące narzędzie podpisu zbudowało lokalny wariant pilot. Android SDK Build Tools 36.0.0 potwierdziły pakiet pl.accessos.pilot, wersję 0.6.3 (26), podpis v2 i zgodność certyfikatu z 0.6.2. Plik wydania to wydania/AccessOS-0.6.3.apk. SHA-256 `987ECF8E4112B7AABAC6D8AB3D04501A73617853F55F1DDC3D6F90A5B752D05C`.
2. Gradle offline na połączonym kodzie. Pięć wybranych klas dotyczących uprawnień, formularzy, pikseli, tras i głosu, 39 sprawdzeń przeszło. Użyto sztucznych pikseli, węzłów i hipotez mowy. Odtworzono błąd zaliczania samego opisu jako wpisanej wartości. W trakcie kontroli poprawiono także błędne założenie testu, który dopisywał do polecenia badany fragment słowa jako samodzielny wyraz.
3. Siedem lokalnych sprawdzeń Node z atrapami przeszło. [Umowa 63](../../backend42/control63.test.mjs), protokoły 61 i 62, uprawnienia, wiązanie z zadaniem oraz ograniczenia głosu. Pierwsza próba potwierdziła brak obsługi rozszerzeń w dotychczasowym kodzie. Sprawdzono składnię modułów oraz zgodność kopii 13 plików lokalnego pakietu. Brak próby połączenia telefonu z nowym backendem.
4. Zero wywołań Qwen i ElevenLabs na potrzeby tej wersji, brak wdrożenia i dodatkowych zakupów. Aktywnego środowiska nie odpytywano. Nie oceniano kosztu dotychczasowej infrastruktury ani tempa rozmowy. Modele, limity i abonamenty pozostały bez zmian. Brak publikacji.

## Zespół i recenzja

- Agent obrazu, e1a27f2. Analiza pikseli, kontrola stref i chronionych kopii. W recenzji wskazał drugi uchwyt, przewijany element na torze, bierny WebView, powiązanie maski z kartą i fałszywy dowód wpisu.
- Agent planowania, 942db29. Graf, odroczone gałęzie i wznowienie, lokalne źródła Google ARTEMIS z rewizji 351ca84. W recenzji wskazał potrzebę ponownej kontroli chronionego okna i odczytania całej poprawki przed jej przyjęciem.
- Agent głosu, d02c7c7. Odróżnienie korekty od zgody i zatrzymania, warunki wyciszania i niepewnego rozpoznania. Sprawdził planistę, powiązanie dotknięcia z kliknięciem i ograniczenia oferty podcelu.
- Koordynator połączył zmiany z trzech oddzielnych drzew, poprawił wykryte problemy, zbudował obsługę kształtów, pól, zgód, granic tożsamości, warstwy sieciowej i zgodnego protokołu, przygotował APK. Context7 dostarczył dokumentację działania klawisza edytora. Równoległość i przegląd wykorzystały lokalne procedury zespołu. Agenci pracowali lokalnie przez Git i Gradle. Nie zlecano prób dostawcom modeli.

## Decyzja o dalszym etapie

Można przejść do prac nad 0.7.x w oparciu o istniejące interfejsy. Ocena realnej autonomii, jakości decyzji, maskowania na rzeczywistych zrzutach, zachowania po otwarciu klawiatury, akustyki, prędkości i użycia z wyłączonym komputerem wymaga późniejszego odbioru. Osobnym warunkiem jest kontrolowane wdrożenie backendu. Użycie na prywatnym telefonie i gotowość do codziennej obsługi nie zostały potwierdzone.