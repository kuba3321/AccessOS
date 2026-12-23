# AccessOS 0.2.0 • próba długiego maila

23 grudnia 2026 r. · Android 16 AOSP, API 36 x86_64 · emulator AccessOS_API36, Pixel 6, 1080 × 2400 · bez TalkBacka, w trybie samolotowym, z wyłączonym Wi-Fi.

[Odsłuchaj cały mail](long-mail.wav) · [Zobacz pauzę](mail-paused.png) · [Spróbuj bez mikrofonu](../../README.md#próba-bez-mikrofonu)

## Co sprawdziliśmy

| Próba | Wynik i materiał z emulatora |
| --- | --- |
| „Przeczytaj wiadomość” | [Wszystkie 20 pozycji po kolei](kolejnosc.txt), 84,8 s od podania komendy do wykrycia [końca](mail-end.png). W nagraniu słychać także sygnały przed lekturą. Zdania 6 i 17 są celowo identyczne. |
| STOP w zdaniu 3 | [Początek maila](mail-opening.wav), [aktywny przycisk STOP](mail-reading.png) i [pauza na zdaniu o bocznej bramie](mail-paused.png). |
| Pytanie poboczne | [Godzina z Androida](mail-clock.wav) zgodna z zegarem. [„Czytaj dalej”](mail-resumed.wav) wraca do początku zdania 3. STOP w czwartym i [„Wróć o jedno zdanie”](mail-back.wav) wracają do trzeciego. |
| Powtórzenie i tempo | Jedno zdanie, potem pauza. [Normalnie](mail-one.wav) 4,00 s, [wolniej](mail-one-slow.wav) 4,78 s. [Zmiana tempa](mail-slower.wav) daje również [widoczny stan](mail-slow.png). |
| „Zakończ”, potem „Czytaj dalej” | [Nagranie obu odpowiedzi](mail-close-all.wav) z dodatkowej próby. Miejsce usunięte, lektura się nie wznawia, głos podpowiada, jak otworzyć wiadomość. [Ekran po próbie](mail-closed.png). |
| Przyciski testowe | Po końcu maila sprawdzono ponowny start, pauzę, cofnięcie, powtórzenie, wznowienie, zwolnienie i przywrócenie zwykłego tempa bez mówienia. |

[Pomiar STOP](sterowanie.txt) dał **219, 172, 125 i 125 ms** od wysłania dotknięcia przez ADB do ostatniego pakietu dźwięku ponad próg 60 w PCM16. W każdej próbie test sprawdzał ciszę po 500 ms do stwierdzenia pauzy. Czasy obejmują opóźnienie ADB i odbioru strumienia. Nie mierzą fizycznego naciśnięcia ani głośnika Samsunga.

## Zakres i ograniczenia

- Wejście stanowiły [polskie komendy](../../tools/phrases.json) wygenerowane lokalnie przez Microsoft Paulina Desktop i podane na wirtualny mikrofon przez gRPC. Aplikacja użyła AudioRecord i Vosk PL. Mikrofon PC był wyłączony w trybie testowym. Nagrania to wyjście dźwięku emulatora. Odsłuchano całą lekturę. Próba z człowiekiem pozostaje do wykonania.
- Głos Justyna WG Głos przez Piper i sherpa-onnx zastąpił Gosię. Przy porównaniu łatwiej było usłyszeć początek słowa „Spotkamy”. To wstępna ocena odsłuchowa. Docelowy głos wybierze użytkownik.
- [Przykładowy mail](../../app/src/main/java/pl/accessos/Mail.kt) ma 20 przygotowanych zdań. Zawiera zmianę godziny z 17:00 na 18:30, wzmiankę o załączniku i prośbę o potwierdzenie do piątku. Brak konta, pobierania maili, otwierania załączników i interpretacji pytań o treść przez API.
- **35/35 testów JVM** przeszło, w tym 14 prób lektury i 5 z [atrapą modelu](../../app/src/test/java/pl/accessos/InterpreterTest.kt). Wszystkie wypowiedzi trafiają do wybranego interpretera. STOP unieważnia spóźnione odpowiedzi. W APK działa wyłącznie wariant offline.
- Kompilacja debug i weryfikacja podpisu v2 zakończone powodzeniem. Lint zgłosił 0 błędów i 3 ostrzeżenia o nowszych wersjach AGP, Gradle i JNA. APK ma tylko uprawnienia do mikrofonu i wibracji. Plik na PC i zainstalowana wersja 0.2.0 (2) na emulatorze mają tę samą sumę SHA-256 `21386e9ae2963d77d13a2e0edc55d1e5b49d47c9f71e0f918cdfc0165e97dcd2`.

## Powtórzenie na tym PC

Zamknij zwykły emulator. Użyj przygotowanego AVD z przyznaną zgodą na mikrofon. Uruchom z katalogu projektu w PowerShellu. Nie dotykaj ekranu podczas prób.

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline testDebugUnitTest lintDebug assembleDebug
.\tools\Start.ps1 -QA
.\tools\AudioCheck.ps1 -Mail
.\tools\Start.ps1 -QA
.\tools\AudioCheck.ps1 -Full
```

[Skrypt prób](../../tools/MailCheck.py) czeka na gotowość, sprawdza stan ekranu i rejestruje dźwięk w `.local`. Pierwsza próba obejmuje sterowanie, druga ciągłą lekturę. Skrypt wymaga Pythona i głosu Pauliny. Po zakończeniu zamknij emulator testowy i uruchom [Uruchom.cmd](../../Uruchom.cmd), aby przywrócić możliwość mówienia przez mikrofon komputera.
