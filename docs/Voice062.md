# Przerwanie zapowiedzi w trakcie zadania

Jeśli włączysz sterowanie głosem podczas zadania, możesz przerwać zapowiedź postępu, pytanie o zgodę lub komunikat o stanie zadania. Powiedz wyraźnie „stop”, żeby zakończyć zadanie. Możesz też powiedzieć „poczekaj”. Gdy Mila przerwie mowę, poczekaj na dwie krótkie wibracje. Wtedy podaj poprawkę, zapytaj o stan lub poproś o wznowienie. Jeśli mikrofon nie zareaguje, użyj przycisku **Stop** na pasku. Po błędzie sprawdź, czy telefon wykonał już ostatni ruch, zanim ponownie zlecisz zadanie.

**Zgodę wyraź dopiero po całym pytaniu i dwóch wibracjach.** Przerwane pytanie nie uprawnia do działania. Powtórz dyspozycję po wibracjach, także gdy zacząłeś mówić podczas zapowiedzi. Końcowy odczyt wyniku następuje już po zamknięciu mikrofonu sterowania.

## Granice rozpoznawania

- [Voice61](../app/src/main/java/pl/accessos/Voice61.kt) korzysta z istniejącej zgody, limitów sesji i [usługi mikrofonowej](../app/src/main/java/pl/accessos/Mic61Service.kt). Przed mową unieważnia poprzednie wejście. [MilaCloudEar](../app/src/main/java/pl/accessos/MilaCloudEar.kt) zwalnia rejestrator. Pozostaje otwarte połączenie z rozpoznawaniem mowy, objęte dotychczasowym rozliczaniem czasu.
- [Barge62](../app/src/main/java/pl/accessos/Barge62.kt) na czas zapowiedzi używa wyłącznie [lokalnego rozpoznawania Vosk](../app/src/main/java/pl/accessos/MilaListen.kt). [Filtr echa](../app/src/main/java/pl/accessos/MilaDialog.kt) porównuje słowa z zapowiedzią. Zwykła wypowiedź wymaga aktywnej redukcji echa i wystarczająco odmiennych słów. Bez redukcji echa zadziałać mogą krótkie, jednoznaczne polecenia przerwania. Wypowiedziane przez Milę słowo „stop” może uniemożliwić rozpoznanie takiej samej komendy w tym fragmencie.
- Sygnał mowy po przejściu filtra natychmiast blokuje kolejne działania i wycisza klip. Dopiero końcowe samodzielne „stop” zamyka sesję. Pozostałe wypowiedzi, błąd po przerwaniu lub brak końcowego wyniku przez 1,6 s powodują pauzę. Sterownik otrzymuje wyłącznie decyzję o zatrzymaniu lub przerwaniu. Do serwera nie są przekazywane próbki ani transkrypcja z tego lokalnego rozpoznawania.
- Po zapowiedzi obowiązuje osłona 600 ms. Po przerwaniu odliczanie rozpoczyna się ponownie, gdy lokalny detektor kończy analizę. Wznowienie wymaga zwolnienia poprzedniego rejestratora i zakończenia osłony. Po samej odpowiedzi użytkownika bez odtwarzania niczego nie dodajemy do czasu oczekiwania. Zachowano osłonę przy początkowym przekazaniu mikrofonu z rozmowy.
- Po wibracjach ponownie obowiązuje [ścieżka Scribe i decyzja modelu](Voice061.md). [Bramka](../app/src/main/java/pl/accessos/Voice61Gate.kt) wiąże odpowiedź z jednym w pełni odtworzonym pytaniem. Przerwanie nie cofa gestu już przekazanego do Androida.

- W oknie odpowiedzi [Voice48Control](../app/src/main/java/pl/accessos/Voice48Control.kt) analizuje w tle ten sam strumień co Scribe. Pierwsze ramki mowy lokalnie wstrzymują akcje. Rozpoznawanie całego krótkiego „stop” może zakończyć zadanie wcześniej niż Scribe. Zgubiona ramka, długa wypowiedź lub szybszy wynik sieci mogą zakończyć lokalną próbę. Ta dodatkowa ścieżka nie daje zgody. Nie gwarantuje zatrzymania w określonym czasie. Przycisk pozostaje niezależny.

## Zakres sprawdzenia

[Testy JVM](../app/src/test/java/pl/accessos/Voice62Test.kt) obejmuje echo pytania, wyciszenie bez zgody, lokalny STOP bez redukcji echa, brak końcowego wyniku, zamknięcie oraz czas ochrony. Testy podstawiają wejście i hipotezy rozpoznawania, używając rzeczywistego filtra słów. Przeszło również [dziewięć testów wcześniejszej bramki](../app/src/test/java/pl/accessos/Voice61Test.kt).

Nie mierzono czasu reakcji, działania akustycznego ani wibracji na urządzeniu. Ładowanie lokalnego rozpoznawania może pominąć początek krótkiej zapowiedzi. Jeśli lokalny mikrofon nie ruszy, pozostaje przycisk **Stop** i możliwość odpowiedzi po zakończeniu pytania. Nie uruchamiano TalkBacka.