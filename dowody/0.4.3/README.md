# AccessOS 0.4.3 • kontrola nad rozmową

Wersja prywatna, podpis APK v2. Wersja kodu 14, pakiet `pl.accessos.pilot`. Instalator lokalny `wydania/AccessOS-0.4.3-pilot.apk`, SHA-256 `1CF3FAC53B18B887B3EC86289A6DA8417ED77316989AE34011869A41CA4071EA`. Źródła w lokalnym punkcie Git `refs/accessos/result043` (dc6ce0d). Stan przed zmianami zachowano w `refs/accessos/base043`. [Nowsza diagnostyka](../0.4.4/README.md).

## Co można zrobić

Po przyznaniu mikrofonu lub odmowie Mila wyjaśnia kolejny krok po polsku. Nadanie uprawnienia samo nie uruchamia nasłuchu. W aktywnej rozmowie „Poczekaj chwilę” przerywa odpowiedź i pozwala pytać dalej. „Mila stop” i „Dobra, wystarczy” kończą rozmowę. Dostępny pozostaje dotykowy STOP. Bez separacji mowy urządzenia i użytkownika nie każda wypowiedź podczas odtwarzania zostanie przyjęta. Po 15 sekundach oczekiwania na pytanie w stanie gotowości Mila kończy nasłuch. Osobny limit 120 s od ostatniego postępu zabezpiecza przed zawieszeniem. W testach sprawdzono też aktywność w 119. sekundzie.

Wariant prywatny bez skonfigurowanego adresu serwera działa lokalnie i nie przyjmuje dowolnego adresu. Laboratorium pozostaje w osobnym pakiecie. [Decyzja o granicach wersji](../../docs/adr/0014-pilot.md) i [konfiguracja serwera](../../docs/Backend042.md).

## Pomiary 24 grudnia 2026

AOSP 36 x86_64, AccessOS_API36 na porcie 5574. Tryb samolotowy, Wi-Fi wyłączone. Wyłącznie syntetyczne pytania i odczyty tego emulatora. Bez testów kont, Samsunga, TalkBacka, płatnych usług i prawdziwego głosu użytkownika.

| Próba | Wynik | Co mierzono |
|---|---|---|
| JVM, Android ART, Node | 293, 323, 430 zaliczonych | Trzy osobne grupy. ART ponownie wykonuje część JVM i rozszerza ją o kontrole Androida. |
| [Mobile QA](mobile.txt) | 21 oznaczeń PASS | Rzeczywista aplikacja testowa, Vosk, Justyna, odtwarzanie, odmowa mikrofonu przez interfejs, błędy transportu, przerwanie, wznowienie, anulowanie, ochrona panelu, atrapa serwera na PC w pętli zwrotnej. Zależność od PC dotyczy tej próby. |
| [Starty](starty.jsonl) | 10 zimnych i 10 ciepłych, 20 powrotów | Od pokazania panelu Live do zgłoszenia gotowości po pełnej ramce mikrofonu. Wlicza „Słucham”, pomija start procesu Androida, wcześniejsze powitanie i dotknięcie. Mediana 2742 ms po uruchomieniu procesu i 1628,5 ms przy ponownym wejściu. Zakresy 2684–2812 i 1561–1808 ms. |
| [Macierz STOP](stop.json) | 40/40 we wcześniejszym zintegrowanym QA tej wersji | Po 10 dotknięć rzeczywistego panelu w czasie słuchania, pracy, zapowiedzi i mowy. Sztuczne wejście, opóźniona odpowiedź po 5 s i rzeczywista synteza telefonu. Ostatni pakiet powyżej progu amplitudy 60 w 92–144 ms dla odpowiedzi i 19–146 ms dla zapowiedzi. Brak słyszalnych pakietów od 500 ms do końca obserwacji po ponad 5 s. |
| Uprawnienia i ekran | Obie ścieżki bez automatycznego nasłuchu, wygaszenie zamyka Live | Osobny test systemowego okna Androida na podpisanym APK. Odsłuch nagrań. Nie jest to próba odblokowania telefonu z PIN. |
| Dwa nagrane pytania w podpisanym APK | Pierwsza próba bez odpowiedzi, powtórka 2/2 | Przy pierwszym podejściu po powitaniu i „Słucham” zabrakło odpowiedzi. W drugiej próbie odsłuchano baterię 100% i 17:49. Nie ustalono jednoznacznej przyczyny. |

W macierzy czas pakietu mierzono po stronie PC względem zegara emulatora. Najlepszy czas zapytania i powrotu przy synchronizacji wynosił 16 i 31 ms, oszacowana zmiana przesunięcia około 3 ms. To wskaźnik czasu zatrzymania strumienia, bez pomiaru akustycznego głośnika. Próba poprzedza ostatnie korekty obsługi echa i uprawnień. Nie podajemy p95 z 10 obserwacji. 145 ms z jednej próby QA to czas od przekazania tekstu do zdarzenia rozpoczęcia dźwięku odpowiedzi o baterii, bez rozpoznawania mowy i prawdziwego dostawcy.

## Usterki i ponowne próby

- Dotknięcie docierało do tła, końcówka gestu zmieniała panel potwierdzenia, po zapisaniu profilu znikała opcja lokalna. Po poprawkach przeszły kontrole panelu i powrotu.
- Pierwsza próba pomiaru STOP błędnie interpretowała zapis o wcześniejszej aktywności jako otwarte okno. Teraz sprawdzamy aktywność na wierzchu oraz sygnał zamknięcia.
- W QA limit 12 żądań w minucie przerwał rozbudowany scenariusz kodem 429. Rozdzielono grupy w czasie, limit po stronie serwera pozostał. Obsługa 401, 403 i 429 ma osobne próby w kolejnej wersji.
- W recenzji poprawiono akceptację niepowiązanych odpowiedzi i końca rozmowy, obsługę częściowego echa i możliwość użycia testowego adresu poza QA. Filtrowanie języka pozostaje przybliżone.

## Powtarzanie

Na odizolowanym AVD sprawdzić nazwę, stan uprawnień, brak przekierowań i wyłączony mikrofon gospodarza. Skrypty [startów](../../tools/Starts043.py), [zgód](../../tools/Permission043.py), [pytań](../../tools/Front042.py) i [STOP](../../tools/Stop043.py) uruchamiać pojedynczo. Ostatni wymaga zainstalowanych dwóch APK QA. Do historycznej próby użyć źródeł właściwego punktu Git. Skrypt startów w bieżącym katalogu zawiera opisaną wyżej poprawkę kontroli powrotu do ekranu głównego wykonaną po zachowaniu punktu 0.4.3. Próbki, środowisko QA i podpis są lokalne. Nie kopiować prywatnego klucza. Plików z wynikami nie sumować jako liczby unikalnych scenariuszy.
