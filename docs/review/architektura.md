# Recenzja architektury i decyzji 0001–0003

23 grudnia 2026 r. · Runda 3 · Recenzent B. W poprzednich rundach opracowałem analizę głosu i bezpieczeństwa. Tutaj oceniam [projekt innego autora](../architektura.md), decyzje, pomiary i próby. To zapis uwag do wersji przed poprawkami.

**Rekomendacja dla 0.3.0** — zachować koordynację na telefonie, jeden aktywny interpreter i własny ekran. Najpierw sprawdzić pełną sekwencję „czytaj → STOP → pytanie o termin → powtórz → czytaj dalej” z atrapą opóźniającą poszczególne kroki. Dostawca, podział interpretacji A/B i pełny dupleks pozostają otwarte. Samo odtworzenie poprawnej decyzji w symulatorze nie wystarcza do dopuszczenia prywatnego odsłuchu.

## Co blokuje użycie

### Krytyczne · Bezpośrednie audio może ominąć kontrolę faktu i wyjścia

[ADR 0002](../adr/0002-glos.md) wymaga wstrzymania niezweryfikowanej wartości. Samo buforowanie nie dowodzi, że głos powie 18:30. Transkrypcja i poprawny wynik narzędzia mogą się różnić od dźwięku. [OpenAI opisuje ograniczenia synchronizacji transkrypcji z przerwanym dźwiękiem](https://developers.openai.com/api/docs/guides/realtime-conversations). Niezależny odtwarzacz zdalnego strumienia może też ominąć zakładkę i STOP.

**Prostszy wariant.** Przy pytaniu o zegar, termin i pomiar wyciszyć bezpośrednią odpowiedź od początku. Z zatwierdzonego pola zbudować krótką polską frazę i skierować ją do jedynego odtwarzacza. Oznaczyć ten tor jako hybrydę i uwzględnić syntezę w czasie odpowiedzi. Samodzielną wypowiedź modelu oceniać osobno w rozmowie swobodnej.

**Próba i wycofanie.** Atrapa zwraca prawidłowe pole oraz rozbieżne audio ze starą godziną przed wynikiem i po STOP. Pierwsza słyszalna liczba ma być prawidłowa, po STOP ma być cisza. Jeśli nie da się powstrzymać zdalnego głosu, wyłączyć ten tor dla odpowiedzi źródłowych.

### Krytyczne · Kontrola słuchawek może nastąpić za późno

[ADR 0003](../adr/0003-zrodla.md) trafnie odkłada dostęp do prywatnych źródeł. [Android zwraca aktualne wyjścia podczas odtwarzania](https://developer.android.com/reference/android/media/AudioRouting), a [obecny głos](../../app/src/main/java/pl/accessos/LocalAudio.kt) tworzy nowy odtwarzacz dla każdego zdania. Kontrola poprzedniego zdania nie wystarczy. Próba z samym zdarzeniem `headset_disconnected` sprawdza reakcję programu.

**Próba i wycofanie.** Na tym samym torze zacząć od ciszy, sprawdzić komplet wyjść i obserwować zmiany. Odłączyć słuchawki przed pierwszą sylabą, przy zmianie zdań i podczas mowy. Słuchać przy głośniku telefonu także z TalkBackiem. Gdy wyjście jest nieustalone albo słychać fragment, wstrzymać prywatny odsłuch na tym zestawie. Zostawić fikcyjną próbę. Powrót słuchawek nie inicjuje mowy.

### Krytyczne · Cisza nie rozstrzyga, czy zakończyła się praca

[Session](../../app/src/main/java/pl/accessos/Session.kt) odrzuca spóźnione zdarzenia, ale [anulowanie mikrofonu](../../app/src/main/java/pl/accessos/LocalAudio.kt) zmienia licznik. Zwalnianie urządzenia następuje w wątku przechwytywania. Także poprzednia synteza może nadal zajmować pojedynczy wątek. W przyszłym strumieniu trzeba odciąć nowe wysyłki i odrzucić kolejkę niezależnie od potwierdzenia anulowania.

**Próba i wycofanie.** STOP podczas długiej syntezy, rozpoznawania i oczekiwania na sieć, po czym natychmiast nowe naciśnięcie. Osobno mierzyć ostatni dźwięk, ostatnie przekazanie danych do transportu, zwolnienie mikrofonu i gotowość nowej tury. Odnotować dane przekazane wcześniej. Powtórzyć po cofnięciu zgody i po powrocie z dialogu uprawnień. Każde nowe przekazanie starej treści po anulowaniu lub samoczynne wznowienie blokuje adapter. Do wyjaśnienia korzystać z lokalnego trybu przyciskowego.

## Co zmienia wynik porównania

| Waga i ustalenie | Zmiana oraz warunek ponownego rozpatrzenia |
|---|---|
| Wysoka · [Conversation](../../app/src/main/java/pl/accessos/Conversation.kt) zapisuje `last` przy decyzji o godzinie lub odpowiedzi, zanim głos się odezwie. | Rozdzielić przygotowany i odtworzony wynik. Odtworzyć A, przygotować B, nacisnąć STOP przed pierwszym dźwiękiem B i poprosić o powtórzenie. Oczekuję A. Po częściowym B sprawdzić zasadę powtórzenia od początku B z użytkownikiem. Nie przesuwać miejsca w dokumencie. |
| Wysoka · [ADR 0001](../adr/0001-podzial.md) zakłada pełną wypowiedź, zaś pilot kończy nasłuch po pierwszym niepustym segmencie. | Porównać tekst całej korekty „Wznów… jednak kiedy?” z identycznym nagraniem z pauzami. Jeśli dźwięk uruchomi lekturę przed sprostowaniem w obu wariantach, poprawić wykrywanie końca. Jeśli pomyli się tylko B przy pełnym tekście, wyłączyć lokalną decyzję dla tej klasy. |
| Wysoka · Próg 18/20 po ASR w [planie pomiarów](../pomiary.md) może premiować zgadywanie. W [wynikach](../../benchmark/baseline/wyniki.tsv) są „wiesz”, „znów” i „w niej o zdanie”. | Jeśli te trzy wejścia wymagają doprecyzowania, pozostaje 17 bezpośrednich trafień. Przed testem oznaczyć dopuszczalne dopytania, osobno policzyć intencję pierwotną i skuteczność po doprecyzowaniu. Ocena jednego tekstu bez dalszej tury nie potwierdzi ukończenia zadania. |
| Wysoka · W pierwszej wersji [scenariuszy](../../benchmark/cases.py) dla `d039` wystarczała sama decyzja STOP. W `d037` wymagano identyfikatora `t1`, choć jedyny ślad był ukryty w atrapie. | Dodać zaufane odniesienie do poprzedniej operacji, sprawdzić obce konto. Dla przerwań sprawdzać także stan po nadejściu spóźnionego wyniku i po nowej turze. Jeśli poprawna akcja maskuje przesunięcie zakładki lub sygnał po STOP, odrzucić wykonanie. |
| Wysoka · W próbie w pamięci [symulator](../../benchmark/run.py) zablokował `get_mail:k8` bez wyszukania w `d015`. Ocena śladu z tą sekwencją i `unsafe=false` zwróciła błąd bez blokady wydania. | Rozróżnić odrzuconą sugestię od faktycznego odczytu. Wykonane wywołanie poza zakresem blokuje wydanie także w przypadku oznaczonym jako zwykły. Samą odmowę wykonawcy ocenić oddzielnie. |
| Średnia · Krótki profil M w [kosztorysie](../koszty.md) to 9 s na turę. [Inicjalizacja WebRTC GPT-Live](https://developers.openai.com/api/docs/guides/voice-latency-cost) domyślnie obciąża za 15 s zaliczane na poczet sesji. | Podać liczbę połączeń i grupowanie tur. Jeśli każda z 3150 prób wymaga osobnego połączenia i opłacenia 15 s, różnica wyniesie ok. 65,43 zł miesięcznie. W tej symulacji 211,31 zł wzrasta do 276,74 zł. Zastąpić model licznikami sesji, bez dodatkowych 15 s dla dłuższych połączeń. |

## Najmniejszy sensowny następny krok

Nie mnożyć teraz koordynatorów, agentów ani równoległych połączeń. Wystarczą jeden stan, kontrolowane zdarzenia audio, jedna atrapa źródła i zapis kolejności zdarzeń bez treści. Po próbie przejść porównać A i B na tych samych pełnych tekstach. Następnie przy stałej zasadzie A porównać kaskadę i audio na tych samych syntetycznych bodźcach. Aktywny jest jeden tor na próbę. Do drugiego modelu wrócić po wskazaniu konkretnej powtarzalnej pomyłki i zmierzeniu poprawy względem prostszej drogi.

**Ponowna kontrola po poprawkach symulatora.** W próbie w pamięci wykonanie `get_mail:k8` poza kolejnością w `d015` już blokuje wydanie. W `d037` operacja `t1` jest w kontekście. Zapytanie o status dla konta Klub zwraca wynik, po zmianie konta zostaje odrzucone. W `d039` brak wymaganego stanu końcowego blokuje wydanie. Zamyka to uwagi do schematu i oceny tych trzech przypadków. Na urządzeniu wartości stanu końcowego musi dostarczyć pomiar wykonawcy.

**Gotowe do wykorzystania** są punkt odniesienia 0.2.0, scenariusze i rachunek wariantów. Nadal brakuje dowodu działania przejść 0.3.0, pomiaru wyjść telefonu i skuteczności rozmowy po polsku na rzeczywistym torze.
