# ADR 0008 · Odczyty Androida w rozmowie z jednym dostawcą

23 grudnia 2026 r. · Status przyjęty dla pilota 0.3.0-device.1 na izolowanym AVD. [Raport i dowody](../../dowody/0.3.0-device.1/README.md).

## Problem i kryteria

Tata powinien móc zadać nieprzewidziane pytanie o telefon, doprecyzować je, przerwać lub wrócić do porównania. Odpowiedź zależy od stanu urządzenia. Potrzebne są aktualne pomiary, krótka odpowiedź po polsku, odróżnienie niepewności od wyniku, ograniczone uprawnienia, potwierdzenie odtworzenia i lokalny STOP. Chcemy osobno ocenić obsługę Androida, wybór narzędzi i głos modelu.

## Rozważane warianty

| Rozwiązanie | Korzyść | Koszt lub ryzyko | Wybór |
| --- | --- | --- | --- |
| Wysłać z każdym pytaniem pełny opis telefonu | Jedna odpowiedź bez kolejnych wywołań | Zbędne dane i koszt, szybka utrata aktualności | Odrzucone |
| Interpretować kolejne zdania regułami | Prosty test znanej wypowiedzi | Brak swobodnego doboru narzędzi | Tylko sterowanie i sprawdzanie kontraktów pozostają deterministyczne |
| Qwen Realtime z ograniczonymi funkcjami i strumieniem bez kontroli | Szybki początek odtwarzania | Po wypowiedzeniu liczby nie można już jej skutecznie wycofać | Zachowane dla starszego testu voice.2 |
| Qwen Realtime, pomiary na żądanie, lokalne obliczenia i wstrzymanie audio do kontroli | Kontrola kolejności i wybranych sprzeczności przed odtworzeniem | Większe opóźnienie, transkrypt od tego samego dostawcy | Wybrane do próby device.1 |
| Model tekstowy na PC i odrębna synteza | Możliwy niezależny odczyt zweryfikowanego tekstu, praca bez sieci | Dwa kroki wnioskowania, widoczne błędy testowanego modelu | Osobny eksperyment i możliwa alternatywa dla odczytów krytycznych |
| Drugi dostawca, obraz ekranu lub AccessibilityService | Szersze zadania | Nowi odbiorcy i większa powierzchnia dostępu | Odłożone do kolejnych odrębnych decyzji |

## Przepływ i granice zaufania

```mermaid
sequenceDiagram
    participant U as Użytkownik lub QA
    participant A as Android
    participant B as Pośrednik na PC
    participant Q as Qwen lub symulator
    U->>A: Ujawnienie zakresu i świeże Mów
    A->>B: Parowanie, tryb, styl i lista odczytów
    B->>Q: Dozwolone funkcje i dźwięk
    loop Jedna lub kilka grup
        Q->>B: Propozycje wywołań
        B->>B: Sprawdzenie całej grupy
        B->>A: Nazwa odczytu bez argumentów
        A-->>B: Odczyt lub przyczyna niedostępności
        B->>B: Sprawdzenie schematu i ewentualne obliczenie
        B-->>Q: Wyniki tej grupy
    end
    Q-->>B: Dźwięk, transkrypt i rozliczenie
    alt Zgodny tekst i dostępny budżet
        B->>A: Audio i numer zakończenia
        A-->>B: Potwierdzenie końca odtwarzania
        B->>B: Zapamiętanie parametrów porównania w RAM
    else Sprzeczność lub niekompletna odpowiedź
        B->>A: Kod błędu bez audio odpowiedzi
        A->>U: Lokalny komunikat i zamknięcie mikrofonu
    end
```

Android dopuszcza odczyt po początku i końcu wypowiedzi, przed pierwszą porcją odpowiedzi. Lista uprawnień sesji jest przecięciem funkcji dostępnych w programie i zadeklarowanych przez klienta. Limit adaptera to 16 deklaracji. Używamy 14 fizycznych odczytów, porównania i zakończenia rozmowy. Rozszerzenie wymaga selekcji narzędzi albo osobnej weryfikacji nowego limitu. Brak zapisu, ścieżek, adresów sieci, listy urządzeń i dowolnych nazw aplikacji. Model może wciąż wybrać zbędny dozwolony odczyt. To jest bariera przed pracą na prywatnym telefonie.

```mermaid
flowchart LR
    Q[Pytanie] --> P[Plan modelu]
    P --> C{Rodzaj porównania}
    C -->|Nowe| N[Liczba i MB lub GB]
    C -->|Dodatkowe| R[Ostatnia odtworzona liczba i rozmiar]
    C -->|Korekta sumy| S[Nowa liczba i poprzedni rozmiar]
    R -->|Brak| D[Dopytanie]
    S -->|Brak| D
    R -->|Dodaj| F[Świeży odczyt miejsca]
    N --> F
    S --> F
    F --> V[Porównaj bajty i wylicz zapas lub brak]
    V --> A[Kontrola i odtworzenie]
    A -->|played| M[Pamięć sesji]
    A -->|Przerwanie| X[Porzuć nowy plan]
```

Rozmiar w gigabajtach przyjmujemy do trzech miejsc po przecinku, w MB do liczby całkowitej. Konwencja dziesiętna 1 GB = 1 000 000 000 B. Odrzucamy ułamkowe liczby plików, zera, przepełnienie i sprzeczne kombinacje pól. Wyliczenie nie rezerwuje miejsca i nie uwzględnia dodatkowych kopii roboczych aplikacji. Dodawanie i korekta przechowują ostatni odtworzony plan do kolejnego potwierdzonego planu lub końca sesji. Zmiana tematu może sprawić, że model błędnie wybierze ten kontekst.

## Podstawa techniczna i niewiadome

- [Android opisuje walidację połączenia](https://developer.android.com/reference/android/net/NetworkCapabilities#NET_CAPABILITY_VALIDATED). Brak [sieci domyślnej dostępnej dla aplikacji](https://developer.android.com/reference/android/net/ConnectivityManager#getActiveNetwork()) może oznaczać także blokadę. Stan [przełącznika Wi-Fi](https://developer.android.com/reference/android/net/wifi/WifiManager#getWifiState()) jest osobnym wskazaniem.
- [Lista urządzeń audio](https://developer.android.com/reference/android/media/AudioManager#getDevices(int)) obejmuje aktualnie podłączone wyjścia. Nie wyznacza trasy odtwarzacza. [Stan adaptera Bluetooth](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter#getState()) nie daje dostępu do danych sparowanych urządzeń. Uprawnienie BLUETOOTH jest ograniczone do API 30. Aplikacja nie prosi o skanowanie ani łączenie.
- Android ogranicza [widoczność pakietów](https://developer.android.com/training/package-visibility). Wybieramy [pięć nazw](../../app/src/main/AndroidManifest.xml). Niewidoczność nie przesądza o instalacji, widoczność nie potwierdza zalogowania. [Stan uprawnienia](https://developer.android.com/reference/android/content/Context#checkSelfPermission(java.lang.String)) dotyczy procesu AccessOS. Nie potwierdza, że czujnik fizycznie działa.
- [Zdarzenia QwenCloud](https://docs.qwencloud.com/api-reference/real-time-multimodal/server-events) pozwalają zestawić fragmenty tekstu z końcowym transkryptem, o ile dostawca przesłał obie formy. Brak identycznych wersji przy ich jednoczesnej obecności blokuje odpowiedź. Gdy docierają wyłącznie fragmenty, nie można udowodnić kompletności. Maksymalny bufor 22 s PCM16 mono przy 24 kHz zajmuje 1 056 000 bajtów przed kodowaniem. Bufor obejmuje końcową wypowiedź, pomija wstępy z wywołaniem narzędzia. Lokalny STOP nie czeka na ten bufor.
- Próg 50 000 mikro-USD obejmuje zliczone odpowiedzi sesji. [Stawki QwenCloud](https://docs.qwencloud.com/models/qwen3-8-omni-flash-realtime) i schemat użycia są sprawdzane po wygenerowaniu odpowiedzi. Zdarzenie rozliczenia przerwanej odpowiedzi może nadejść później. Ostatniej należności po utracie łączności może zabraknąć. Obowiązuje rachunek dostawcy.
- [Testy serwera](../../bridge/test/device-safety.test.mjs), [próba błędnego procentu](../../dowody/0.3.0-device.1/device-evidence.txt) i [wyniki modelu na PC](../../dowody/0.3.0-device.1/device-final.jsonl) uzasadniają kontrolę przed odtworzeniem. Filtr wykrywa tylko wybrane twierdzenia. Nie zastępuje niezależnego sprawdzenia dźwięku, intencji czy każdego argumentu narzędzia.

## Warunki powrotu do decyzji

**Weryfikacja 23 grudnia 2026.** [W trzech próbach QwenCloud](../../dowody/0.3.0-device.1/QWEN.md) dwie wypowiedzi przeszły do głośnika bez odczytu. Trzecia została zatrzymana. W rozmowie z poprawką terminu model prawidłowo dodał liczby, lecz zignorował wcześniejszy wymóg. Dla rozmów bez skutków zostawiamy sprawdzanie odpowiedzi przed odtworzeniem. Skrócenie zwłoki sprawdzimy najpierw przez krótsze odpowiedzi i grupowanie odczytów. W kolejnej iteracji rozdzielić warunki konieczne od preferencji i sprawdzać wykonalność proponowanego planu poza rozmówcą. Porównać fakty wypowiadane z kontrolowanych danych i swobodną syntezę na tych samych wejściach. Zmiana modelu bez sprawdzania wyniku pozostawia ryzyko naruszenia warunków.

Porównać jakość oraz czas do pierwszego dźwięku z kontrolowaną syntezą zweryfikowanych faktów po uzyskaniu zgody na test QwenCloud. Jeśli dostawca gubi znaczenie pytań, źle odczytuje liczby, zmienia werdykt lub zwłoka utrudnia przerwanie, przejść do osobnego generowania faktów i ich odczytu. Przed prawdziwymi danymi potrzebne są niezależna ocena zasadności odczytów, próby na Galaxy z TalkBackiem, badanie echa oraz kontrola rozbieżności mowy i transkryptu. Operacje ze skutkami wymagają odrębnej decyzji o potwierdzaniu i kontroli wyniku.
