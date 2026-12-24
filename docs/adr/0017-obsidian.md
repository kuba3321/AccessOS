# ADR 0017 · Rozmowa przez Cloud Run i Obsidian

25 grudnia 2026 · wdrożony pilot, odbiór jakościowy otwarty. [Wyniki](../../dowody/0.4.7/README.md).

## Problem i decyzja

Użytkownik musi móc zmienić temat, zatrzymać odpowiedź i usłyszeć stan telefonu. Priorytety to trafność, kontrola danych, opóźnienie i koszt. Po porównaniu [43 nagrań](../ASR047.md) domyślną drogą chmurową jest Scribe v2 Realtime. Vosk zostaje lokalnie bez nowej zgody. Qwen ASR Realtime miał więcej błędów na wspólnych próbkach. Nie zmieniamy odbiorcy po awarii. Aktywną sesję ograniczamy do 180 s. Chronimy mikrofon w czasie lokalnej odpowiedzi z pomiarami, kosztem możliwości przerwania głosem podczas tego odczytu. Dotyk zamyka rozmowę niezależnie od rozpoznania słów.

Telefon przekazuje strumień do uwierzytelnionego /v3/listen przez WSS. Serwer zamyka bezczynny strumień dostawcy przed obserwowanym rozłączeniem, a przy kolejnym dźwięku może go otworzyć. Połączenie telefonu pozostaje aktywne. Limit rezerwuje czas także w przerwie. Audio, treść i sekrety nie należą do diagnostyki.

Po transkrypcji /v2/turn używa Qwen3.8 Flash. [Wyniki Max](../Score047.md) przemawiają za pilotażem Max również przy prostych odczytach. Koszt modelu na turę wzrósł 13,36 razy, więc zmiana domyślnego modelu czeka na decyzję właściciela. Nie stosujemy drugiego wywołania do klasyfikacji trudności. Jedno narzędzie liczy, inne przesuwają datę i godzinę, a odczyt wykonuje telefon. Sprawdzenie argumentów nie gwarantuje prawidłowego wyboru działania ani składników.

Tekst Qwena płynie strumieniowo do serwera. Narzędzia, wynik i deklaracje wymagają zamkniętego, zwalidowanego komunikatu przed oddaniem zdań do syntezy. Ryzyko późnego wywołania narzędzia lub niezgodnego zakończenia przeważyło nad korzyścią czytania niepełnej odpowiedzi. Kolejny eksperyment powinien osobno mierzyć bezpieczny, zamknięty pierwszy fragment oraz czas rozmowy z pomiarami urządzenia. Obsidian używa Kotlin i Android Views. Lektura i przerwanie nie wymagają obserwacji animacji.

## Przywracanie

Poprzedni kod i APK zabezpieczono w refs/accessos/natural046 i wydania/AccessOS-0.4.6.apk. Przed zmianą ruchu sprawdzić aktualną rewizję i zgodność formatu licznika. Potwierdzono istnienie poprzedniej rewizji, nie przełączano użytkowników z powrotem. Przy awarii uniemożliwiającej bezpieczne działanie zakończyć sesje, wyłączyć Scribe w telefonie i przywrócić ruch poleceniem operatora.

```
gcloud run services update-traffic mila --region europe-central2 --project PROJECT_ID --to-revisions mila-00012-gur=100
```

Sprawdzić kontrolę dostępu, odczyt lokalny i STOP. Nie cofać ani nie zerować liczników. Starszy APK ma niższy numer wersji. Preferować nowe podpisanie starych źródeł z wyższym numerem. Odinstalowanie usuwa profil i wymaga ponownego parowania.

Ponowna decyzja jest konieczna po odsłuchu na Galaxy, nowej próbie po zmianie instrukcji modelu, zmianie ceny lub stwierdzeniu błędu ujawniającego dane. Model i transkrypcja nie mogą samodzielnie zezwalać na operacje nieodwracalne.
