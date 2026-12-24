# AccessOS 0.4.5-voice.2 · Warszawa · 24 grudnia 2026

[Połączenie Galaxy](../../docs/SamsungVoice.md) · [Konfiguracja](../../docs/Backend042.md) · [Odczyt głosów](../../docs/Voices045.md)

Uruchomiono usługę Cloud Run `mila` w `europe-central2` w projekcie właściciela. Rewizja `mila-00003-phh`, 100% ruchu. Node 24, obraz `sha256:a5bf8bc76d066f510c8e9f593bb70278564dc7d870f0bc8375bb70804b87c236`. Google Cloud Build otrzymał sześć plików z backend42, bez kodu telefonu, próbek, danych kont i sekretów. Konto `mila-build` ma dostęp do źródeł w osobnym zasobniku oraz zapis obrazu w oddzielnym repozytorium. Konto `mila-runtime` jest osobne. Potwierdzono Secret Accessor wyłącznie na trzech wymaganych sekretach (klucze usług i skrót kodu), wersja 1 każdego. Bez przypisania roli projektowej i bez utworzonych kluczy konta serwisowego.

Adres HTTPS dopuszcza ruch z telefonu. Każda trasa wymaga kodu. W prywatnym trybie kontroli przed podłączeniem dostawców uzyskano 403 z internetu bez uprawnień Google, 401 bez kodu przy poprawnym dostępie Google i 200 z obiema warstwami. Po udostępnieniu wejścia brak lub błędny kod daje 401. Nieobsługiwany głos z prawidłowym kodem daje 400. Wybrano globalną usługę ElevenLabs, standardowe przechowywanie, Flash v2.5 i polskie PCM mono 24 kHz. Qwen3.8 Flash International otrzymuje tekst przez Singapur. Wartości odczytów telefonu nie trafiają do syntezy zdalnej. Nie włączono usługi monitorowania treści.

Skalowanie 0–1, 1 CPU, 512 MiB, 4 równoległe żądania, 40 s. W pilocie zachowano ochronę kosztów procesu do 50 tur i 1800 znaków, 12 tur i 48 syntez na minutę. Liczniki procesu resetują się przy restarcie i nie gwarantują maksymalnej kwoty na fakturze. Odcięcie telefonu przez przywrócenie wymogu Invoker IAM oraz zmianę wersji skrótu opisałem w [procedurze wycofania](../../docs/Backend042.md#odwołanie-i-wycofanie). Nie wydawaj nowego kodu bez podmiany skrótu na serwerze.

Podpisany APK v18 `wydania/AccessOS-0.4.5-voice.2.apk`, SHA-256 `bd54ba57a3063a8615da624ee655210b19d40cfba4ff8001d9969e7149b7ca0f`. Potwierdzono podpis v2, zgodność 15 próbek oraz adres w DEX. Skan 421 wpisów pod kątem nazw plików i znanych markerów w DEX jest kontrolą pomocniczą. 197 testów Node, w tym odrzucanie niezgodnego formatu audio i odpowiedzi z samych cyfr.

## Próby

- Serwer. [Elara](elara1.wav), [Hekate z odpowiedzią Qwena o Bluetooth](hekate1.wav) i [Lira](lira1.wav). Nagrania lokalne z rzeczywistej usługi.
- Izolowany AOSP Android 16, 5576, zero kont, mikrofon PC wyłączony. [Online](Online.png) po restarcie oraz [wybór Elary](Wybor.png). Operator wprowadził kod telefonu, wybrał ustawienia, rozpoczął i zakończył rozmowę. Telefon sam połączył się przez HTTPS, bez adb reverse i bez serwera na PC. Testy używają cyfrowego wejścia mikrofonu emulatora. Nagrania wyjścia mogą pomijać okresy bez buforów i nie służą do wyliczania opóźnień.
- [Stan baterii](Bateria.wav) podano zgodnie z Androidem (100%). Kolejna próbka „Skąd wiesz?” nie wywołała kolejnego żądania. Nie ustalono przyczyny. W jednej z prób powtórkowych sam emulator zgłosił timeout wstrzykiwania dźwięku, bez żądania do dostawcy.
- [Pierwsza próba matematyczna](Matematyka-przed.wav). [Pierwsze pytanie](Pytanie1.wav), [nawiązanie](Pytanie2.wav). Elara wypowiedziała odmowę. Telemetria potwierdziła odmowę formatu, bez przechowywania surowej treści. Brak interpunkcji jest odtworzoną hipotezą. Odrzucono pomysł automatycznego akceptowania liczb, ponieważ samodzielna liczba mogłaby udawać odczyt baterii. Zmieniono instrukcję dla modelu. Po zmianie bezpośrednio przez API uzyskano „Pięć.”, „Dziesięć.”, a dla pytania o procent baterii polecenie odczytu `now.battery`. Filtry nie dają gwarancji poprawności wszystkich odpowiedzi.

- [Powtórka krótkiej wersji](Matematyka-po.wav). Po poprawce „Pięć”, następnie błędnie „Dwa”. Lokalny test tej samej drugiej próbki na modelu Vosk odczytał „dwa razy dwa” zamiast „a razy dwa”. Produkcyjny APK nie loguje wypowiedzi, więc jest to przesłanka, nie dowód źródła błędu na żywo.
- [Cztery tury z Elarą](Rozmowa.wav) · [ekran](Odpowiadam.png). Jedno uruchomienie, następnie [działanie](Pytanie1.wav), [pełniejsze nawiązanie](Pytanie3.wav), [tryb samolotowy](Pytanie4.wav) i [Wi-Fi](Pytanie5.wav). Z nagrania słychać „Pięć”, „Dziesięć”, ogólne wyjaśnienie i niepotrzebną odmowę. Wi-Fi dało odmowę kategorii claim. Przy osobnej próbie tekstowej ze skróconą historią serwer odpowiedział. Treść wyjaśnienia o radiu jest zbyt ogólna. Nie potwierdzono poprawności porad dla każdego urządzenia.
- Głos użytkownika w próbach to syntetyczne, fikcyjne nagrania podane przez gRPC do wejścia audio AVD. Głos asystenta pochodzi ze strumienia wyjściowego AVD. Każda sesja wymagała zgody i rozpoczęcia. Między pytaniami nie naciskano przycisku. ADB i gRPC służyły jako aparatura testowa, a HTTPS prowadziło wprost do Cloud Run. Nie przetestowano fizycznego Samsunga, rzeczywistego głosu, głośnika w pokoju, TalkBacka ani fizycznego wyłączenia komputera.
- [Zmiana głosu na Lirę](Zmiana-glosu.wav). Po [prośbie](Pytanie9.wav) padło „Teraz mówi Lira”. Po sesji ustawienia pokazały „Głos rozmowy. Lira”. [Pytanie o internet](Pytanie10.wav) dało prawidłowe wyjaśnienie. [Jak się połączyć](Pytanie11.wav) skończyło się niepotrzebną odmową kategorii claim. Po STOP potwierdzono ekran główny. Suma instalacji była zgodna z wydaniem. Odinstalowano pilota z 5576 i wyłączono to AVD.

[Posłuchaj rozmowy z Elarą](Rozmowa-montaz.wav) · [Posłuchaj zmiany na Lirę](Zmiana-glosu-montaz.wav). Montaże łączą osobne ścieżki wejścia i wyjścia. Skrócono pauzy i pominięto koniec po STOP. Oryginały zachowano lokalnie, poza Git.

## Pomiar i ograniczenia

[Metryki bez treści](metrics.json) obejmują testy bezpośrednio przez serwer, wytworzenie pytań oraz próby AVD. Łącznie 17 wywołań Qwen (szacunek 0,00425467 USD z użycia tokenów) i 25 syntez ElevenLabs (998 znaków tekstu, suma wskazań character-cost 497). Bez zmiany planu. Brak danych o ostatecznych opłatach Google. Małe paczki 4 pytań i 300 znaków były założeniem organizacyjnym prowadzącego. właściciel zgodził się na kolejne uzasadnione próby bez takich podziałów. Zachowano ochronę przed nadużyciem w pilocie.

| Pierwsze dane przekazane przez serwer | Minimum | Mediana | Maksimum |
|---|---:|---:|---:|
| Plan lub odpowiedź Qwen | 984 ms | 1987 ms | 2631 ms |
| Audio ElevenLabs | 105 ms | 132 ms | 1526 ms |

Pomiar serwera nie obejmuje rozpoznawania mowy, łącza do telefonu i rozpoczęcia odtwarzania. Plan przed wydaniem czeka na komplet zdarzeń. To nie jest pomiar pierwszego tokenu. Za mało próbek do raportowania p95. Wszystkie 42 żądania zakończyły się technicznie poprawnie, w tym 3 odmowy filtra (1 format, 2 claim).

W filtrze planu udało się odtworzyć odrzucenie „Wybierz dostępną sieć Wi-Fi.” przy akceptacji „Wybierz sieć Wi-Fi.”. Połączenie słów o dostępności i sieci wygląda dla tej reguły jak deklaracja stanu. Bez surowego tekstu brak pewności, które wyrażenie wywołało obie odmowy w rozmowie. Nie wyłączono zabezpieczenia. Kryterium następnej poprawki to przepuszczanie ogólnych instrukcji przy dalszej blokadzie deklaracji stanu bez pomiaru, także w historii.

Przegląd zespołu objął IAM i niezależną kontrolę konfiguracji, weryfikację typu strumienia audio oraz filtrów liczb, a także testowalność na Galaxy i instrukcję parowania. Koordynator porównał głosy z biblioteką ElevenLabs, wdrożył usługę, poprawił obsługę wyniku obliczeń i wykonał testy. Do obsługi bez pomocy nadal przeszkadza przepisywanie długiego kodu i brak automatycznego odczytu wyniku konfiguracji.
