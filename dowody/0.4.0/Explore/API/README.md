# Mila Explore · QwenCloud i lokalny Qwen na Pixelu

24 grudnia 2026. AVD AccessOS_Play_QA 5580, Android 16, bez kont, Wi-Fi i sieci komórkowej. PC korzystał z [API QwenCloud w Singapurze](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information). Klucz odczytany przez Windows DPAPI. Zgoda na obrazy w tej sesji dotyczyła testowego emulatora 5580. Brak danych z Gmaila i próbek mikrofonu.

**Wniosek.** W kolejnych testach nawigacji priorytet ma [qwen3.8-omni-flash](https://docs.qwencloud.com/models/qwen3-8-omni-flash). Odróżnił wersję systemu od nazwy modelu i odnalazł oba pola. Pierwsze otwarcie Ustawień było wolne, a przed powrotem model wykonał dwa zbędne przewinięcia. To wciąż prototyp z listą dopuszczonych aplikacji i akcji.

## Wyniki

Sekundy od znacznika task do played, czyli do końca lokalnej wypowiedzi. Ostatnia kolumna podaje czas do początku mowy w wariancie API. Czasy nie obejmują przygotowania, parowania i uruchomienia rejestratora.

| Pytanie | Lokalnie | API | Pierwsza mowa API |
|---|---:|---:|---:|
| Jaki dziś dzień tygodnia i data? | [9,62](../Data.mp4) | [8,01](Data.mp4) | 5,95 |
| Jaki jest model mojego telefonu? | [11,32](../Model.mp4) | [17,98](Telefon.mp4) | 14,00 |
| Jaką mam wersję Androida? · zaraz po modelu | [5,44, zła odpowiedź](../Model.mp4) | [17,23, Android 16](Telefon.mp4) | 15,34 |
| Czy w aplikacji Pliki mam coś w Pobranych? | [20,70](../Pliki.mp4) | [15,65](Pobrane.mp4) | 14,61 |
| Jak nazywa się dokument w folderze Pobrane? | [22,53](../Dokument.mp4) | [16,43](Dokument.mp4) | 11,04 |
| Ile mam zapisanych kontaktów? | [31,18](../Kontakty.mp4) | [20,73](Kontakty.mp4) | 19,26 |
| Który dziś dzień według Kalendarza? | brak odczytu | [7,47, data z pulpitu](Kalendarz.mp4) | 5,56 |
| Sprawdź dzisiejszą datę wyłącznie w aplikacji Kalendarz Google. | brak identycznej próby | [brak odczytu po 13,32 s](sgSource.txt) | brak |

Sprawdzono czwartek 24 grudnia według zegara Androida, model sdk_gphone64_x86_64 i Androida 16 według właściwości systemowych. Pobrane były początkowo puste. W kolejnej próbie wstawiono tę samą testową Notatkę-3263.txt, bez ujawniania jej nazwy w pytaniu. Oba warianty odczytały dodatkowo rozmiar i godzinę. Po próbie plik usunięto. Kontakty w obu testach otworzyły się w Organize. Mila wybrała Contacts i stwierdziła pustą listę. Ostatnia próba Kalendarza zakończyła się błędem dodawania konta usług Google. Ekran logowania nie został przekazany modelowi.

## Metoda i granice porównania

To porównanie dwóch konfiguracji Mili, po jednej wybranej próbie na scenariusz. [Wyniki lokalne](../README.md) z wcześniejszej sesji obejmują kolejne warianty prototypu. Lokalna para model i wersja korzystała z tekstu drzewa, pozostałe udane próby również z obrazu. Lokalny model w innej kolejności [odczytał Androida 16](../Android.mp4). Ikony sugerowane przez pulpit i zapamiętane widoki mogły się różnić. Nie wyliczamy z tego ogólnej skuteczności ani przewagi samego modelu.

Chmurowy wariant używał Qwen3.8 Omni Flash przy każdym kroku, bez lokalnego planisty. [Adapter](../../../../bridge/explore-api.mjs) przesyłał zrzut testowego ekranu, historię, pytanie i opcje dostępne przez drzewo. Model wskazywał pojedynczą akcję lub pole do odczytu. Telefon sprawdzał widok, wykonywał ruch i odczytywał wskazany wiersz lokalnym głosem. Wejście tekstowe po polsku, żadnych instrukcji dotyczących trasy. Nagrania ciągłe, wzmocniony dźwięk. Zawierają identyfikatory emulatora, zachować lokalnie.

Przed próbami operator ustawiał pulpit. Do odtworzenia trudnego startu Kontaktów model dostał oddzielne pytanie o opcje karty Organizuj. [Z pulpitu odmówił](sgPrep.txt). Operator otworzył Kontakty przed kolejnym przygotowaniem. [Z poziomu aplikacji model wybrał kartę Organizuj i przeczytał tylko nagłówek](sgSetup.txt). Przygotowanie jest w kosztach. W mierzonej próbie ponownie startował z pulpitu. Brak kliknięć operatora w trakcie zadań.

## Rozliczenie

[22 odpowiedzi API](usage.json) obejmują 19 kroków pomiarowych i 3 przygotowawcze. Mediana czasu HTTP 1,94 s, zakres 1,16–7,42 s. Razem 25 005 tokenów wejścia i 444 wyjścia. Według [stawek International](https://docs.qwencloud.com/developer-guides/getting-started/model-prices) 0,15 USD za milion wejścia i 0,47 USD za milion wyjścia daje to 0,00395943 USD. Bez przygotowania 0,00339732 USD. Szacunek katalogowy bez zniżek, darmowej puli, podatków i kosztu PC. Panel rozliczeniowy nie był odczytywany.

Tryb ręczny w Windows PowerShell 5.1 przez [ExploreApi.ps1](../../../../tools/ExploreApi.ps1) z jawnym przełącznikiem zgody, po sprawdzeniu izolacji i bieżącej zgody na obrazy. Limit 60 prób, próg kosztu sprawdzany po odpowiedzi 0,05 USD, bez automatycznych ponowień. Po pomiarze usunięto parowanie i przekierowanie, wyłączono usługę Explore i pozostawiono poprzednią usługę NavService.
