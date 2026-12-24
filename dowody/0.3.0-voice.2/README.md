# AccessOS 0.3.0-voice.2 · Sam Qwen

Na prośbę właściciela uruchamiamy także wariant z jednym dostawcą. [Testuj-Qwen.cmd](../../Testuj-Qwen.cmd) pokazuje zakres pojedynczej próby. Enter anuluje. Tylko po wyrażeniu zgody na zakres i koszt wpisz `TEST QWEN`. Po uruchomieniu AVD wklej klucz w maskowane pole **Klucz QwenCloud, Singapur**. Po udanym teście `TAK` odtwarza nagranie z `.local\qwen-live.wav`. Klucz jest potrzebny raz na sesję. Nie wpisuj go w czacie, kodzie ani w pliku.

## Granice próby

- Serwer wymaga osobnego zakresu zgody i trybu parowania. Klient Androida przedstawia głosowo jedynego odbiorcę. [Reguły QwenCloud](../../bridge/QWEN.md) i [region klucza](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information) pozostają takie jak w wariancie hybrydowym.
- Wariant `voice-qwen` przekazuje Qwenowi mowę syntetyczną, styl, instrukcje i ewentualne odczyty z emulatora. Nie tworzy adaptera OpenAI. Dostępne są cztery rodzaje odczytów i zamknięcie rozmowy. Qwen sam rozwiązuje trudniejsze zadania. Brak delegacji i analizy równoległej. To osobny wariant do porównania z [ADR 0007](../../docs/adr/0007-rozmowa.md).
- Czas do 180 s. Próg 0,05 USD po odpowiedzi nie gwarantuje górnej granicy kosztu. Należy sprawdzić warunki konta. Próba nie używa mikrofonu komputera. Nagranie wyjścia emulatora zostaje na PC. Realne działanie usługi, uprawnienia konta i wymowa Tiny pozostają do sprawdzenia.
- Agent Android zmienił zapowiedź i oznaczenia oraz dodał testy. Agent modeli wyłączył zlecenia Sol i ograniczył narzędzia. Agent głosu rozdzielił warianty symulatora. Koordynator połączył tryby po stronie komputera, dodał skrypt i test izolacji oraz wykonał testy na emulatorze.

## Dowody lokalne

Na skonfigurowanym PC bez kosztu można uruchomić `powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -QwenOnly`. [Scenariusz](qwen-avd.txt) objął dwa pytania syntetyczne, odczyt poziomu baterii z Androida, zakończenie odtwarzania i STOP. Mikrofon hosta pozostawał wyłączony. [Ekran](voice-home.png) i [nagranie](qwen-demo.wav) dotyczą wariantu `voice-qwen-test`. Sterowanie odpowiedziami było symulowane, głos wygenerowano lokalnie. Prawdziwy odczyt baterii nie sprawdza jeszcze, czy model poprawnie wymówi liczbę.

- [Testy Androida na AVD 36](qwen-art.txt) przeszły 144/144, w tym [127 na JVM](jvm.txt).
- [Testy Node](qwen-node.txt) przeszły 136/136. Obejmują pojedynczy klucz, rozdzielenie zgód, listę udostępnionych funkcji i brak żądań do OpenAI przy symulowanym połączeniu.
- [Testy Python](python.txt) przeszły 28/28. [Lint](lint.txt) wykazał trzy ostrzeżenia wersji i zero błędów.
- [Weryfikacja pakietu](apk.txt) obejmuje podpis, uprawnienia i zgodność skrótu z kopią na AVD.
