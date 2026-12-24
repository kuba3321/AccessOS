# Android 0.4 • asystent systemowy i dwa środowiska prób

Stan na 24 grudnia 2026 r. Dotyczy środowiska na PC i integracji Androida. Ocenę trafności poleceń, jakość mowy i ślady poszczególnych prób należy zestawiać oddzielnie. Dotychczasowy [pilot device.3](../dowody/0.3.0-device.3/README.md) pozostaje punktem odniesienia.

## Pixel 10 Pro XL z Google Play

Uruchomiono oddzielny profil `AccessOS_Play_QA` w `.local/play-avd`. Użyto wspólnego SDK, obrazu `system-images;android-36;google_apis_playstore;x86_64` w rewizji 7 i definicji sprzętu `pixel_10_pro_xl`. Pierwszy start wykonano przez narzędzia SDK. Te same czynności odtwarza [PixelPlay.ps1](../tools/PixelPlay.ps1). Nie usuwa profilu ani danych AOSP. Uruchom w Windows PowerShell z katalogu projektu. Gdy emulator już działa, wykonaj tylko ostatnie polecenie.

```powershell
powershell.exe -NoProfile -File tools/PixelPlay.ps1 -Mode Prepare
powershell.exe -NoProfile -File tools/PixelPlay.ps1 -Mode Start
powershell.exe -NoProfile -File tools/PixelPlay.ps1 -Mode Check
```

`Prepare` korzysta z zaakceptowanej licencji SDK. Zatrzymuje się, gdy wymagana jest nowa zgoda. Sprawdza ścieżkę, system i profil przed zmianą nowo utworzonej konfiguracji. `Start` wymaga wolnych portów 5580, 5581 i 8562. Uruchamia emulator bez okna, zapisu migawki, kamer i dostępu do mikrofonu PC. Po starcie włącza tryb samolotowy i wyłącza Wi-Fi. Te ustawienia po starcie nie gwarantują izolacji sieci w trakcie pierwszego rozruchu. Nie loguj się do usług Google. `Check` tylko sprawdza istniejącą instancję. Po starcie wykonano tę kontrolę również z Windows PowerShell 5.1.

| Obserwacja w działającym AVD | Co potwierdzono |
| --- | --- |
| Obraz i launcher | Android 16, API 36, `user`, `ro.debuggable=0`, ADB z UID 2000, obecne `com.android.vending` i Pixel Launcher jako domyślny ekran główny. Nawigacja `navigation_mode=2` i aktywny systemowy wariant gestów. |
| Wyświetlacz | 1344 × 2992, 480 dpi. Tryb wyświetlacza i VSync 120,00001 Hz. Android raportował renderowanie 120,00001 Hz przy starcie i 60,000004 Hz w czasie późniejszej kontroli. Płynność animacji aplikacji wymaga pomiaru klatek. |
| Sprzęt | Log startowy potwierdza WHPX oraz translator OpenGL na AMD Radeon RX 9070 XT. 4096 MB RAM dla emulatora. |
| Izolacja | `emulator-5580`, gRPC na `127.0.0.1:8562` z `-grpc-use-token`, brak `-allow-host-audio`, tryb samolotowy 1, Wi-Fi 0. Żadnego automatycznego nadania roli lub uprawnienia. |

Pierwszy test weryfikatora wymagał stałego renderowania 120 Hz i odrzucił sprawny tryb wyświetlacza. Teraz kontroluje tryb i osobno podaje chwilową wartość renderowania. Danych o rzeczywistym FPS aplikacji nie wolno wyprowadzać z konfiguracji wyświetlacza. Dokumentacja Androida opisuje [obrazy Google Play bez roota](https://developer.android.com/studio/run/managing-avds), [akcelerację](https://developer.android.com/studio/run/emulator-acceleration) i [sterowanie z wiersza poleceń](https://developer.android.com/studio/run/emulator-commandline). Użyte przełączniki audio, gRPC i VSync potwierdza lokalne `emulator.exe -help-all` dla wersji 37.3.10.

### Dźwięk i zakończenie

Dla syntetycznego wejścia należy jawnie wskazać port 8562 i profil Play w sterowniku prób. Stare skrypty zawierają własne numery AVD. Nie należy uruchamiać ich w ciemno z oczekiwaniem, że same przełączą cel. Przed podaniem próbki i po zamknięciu strumienia sprawdź przez `getMicrophoneState`, że `realAudioEnabled` jest wyłączone. Zgoda na mikrofon aplikacji w Androidzie jest odrębnym ustawieniem. Skrypt sprawdza flagę procesu, nie testuje sygnału dźwiękowego. Kontrola tokenu gRPC pozostaje po stronie sterownika. Nie wypisuj wartości tokenu.

Opcję `-Mode Start -HostMicrophone` przygotowano na odrębną świadomą próbę z rzeczywistym głosem. Wymaga dodatkowego wpisania słowa MIKROFON. Nie korzystano z niej w QA. Zwykła kontrola odrzuca taki proces. Aby przywrócić syntetyczne QA, zakończ tę instancję i użyj zwykłego `Start`. Przed zatrzymaniem zawsze porównaj nazwę instancji z `AccessOS_Play_QA` i upewnij się, że nie trwa inna sesja.

```powershell
$adb = '.\.local\sdk\platform-tools\adb.exe'
& $adb -s emulator-5580 emu avd name
```

Wyłącznie po potwierdzeniu tożsamości i zakończeniu bieżącej próby można wydać `& $adb -s emulator-5580 emu kill`. Skrypty nie uruchamiają `adb root`, `kill-server` ani instalacji zbiorczej.

## Wywołanie i granice sesji

[SystemAssistant.kt](../app/src/main/java/pl/accessos/SystemAssistant.kt) korzysta z [roli asystenta](https://developer.android.com/reference/android/app/role/RoleManager#ROLE_ASSISTANT), [VoiceInteractionService](https://developer.android.com/reference/android/service/voice/VoiceInteractionService) i [VoiceInteractionSession](https://developer.android.com/reference/android/service/voice/VoiceInteractionSession). Użytkownik sam wybiera rolę w systemowym oknie. Przed pokazaniem sesji sprawdzamy aktywność usługi, rolę, stan blokady i włączony ekran. Nadanie roli nie zastępuje zgody na mikrofon ani jawnego wyboru odbiorcy danych.

- Kod rozpoznaje źródło systemowe wyłącznie po `SHOW_SOURCE_ASSIST_GESTURE` lub `SHOW_SOURCE_PUSH_TO_TALK`. Odrzuca niejednoznaczne zestawy źródeł. Przekazuje wynik do `LiveCoordinator.show(trustedGesture)`. Dopuszczenie nasłuchu i obsługa zgód pozostają zadaniem koordynatora.
- Publiczne wejście `android.intent.action.ASSIST` wymaga dodatkowego świadomego działania. Nie kopiuje parametrów ani flag dostarczonych przez wywołującą aplikację. Ślad debug zawiera flagi źródła oraz zmiany stanu bez treści ekranu i poleceń.
- Usługa i sesja wyłączają kontekst oraz zrzuty przez [setDisabledShowContext](https://developer.android.com/reference/android/service/voice/VoiceInteractionService#setDisabledShowContext(int)). Otrzymane mimo to dane asysty i obrazy są ignorowane. Odrębna usługa nawigacji ma własne ograniczenia do testowych pakietów.
- [Deklaracja XML](../app/src/main/res/xml/system_assistant.xml) nie dopuszcza uruchomienia z ekranu blokady ani lokalnej interakcji inicjowanej przez obcą aktywność. [Definicja AOSP](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/res/values/attrs.xml#9792) wymaga ustawienia `recognitionService` również od Androida 12. Prywatny komponent zwraca błąd rozpoznawania, bez otwierania wejścia audio.
- Okno jest przezroczyste. [Region dotyku](https://developer.android.com/reference/android/service/voice/VoiceInteractionSession.Insets#touchableRegion) pochodzi z bieżących granic kontrolek. Po zmianie ich położenia widok powinien wywołać `requestLayout()`. Obwódka nie powinna należeć do regionu dotyku. Samo przejście pomiędzy dozwolonymi widokami nie zależy od `MainActivity.onPause`.
- Wstecz, zamknięcie okien systemowych, wygaszenie, blokada, utrata roli oraz zniszczenie sesji wycofują bieżącego właściciela. Sprzątanie rozpoczyna się od jego unieważnienia, aby spóźniona próba zamknięcia nie zakończyła nowej sesji. Krótka blokada ponownego otwarcia używa systemowego progu podwójnego dotknięcia.

Po wyborze roli na odblokowanym emulatorze można porównać trzy wejścia w odrębnych próbach. Zakończ poprzednią próbę i odczekaj przed kolejną. Kod diagnostyczny `trusted=true` określa źródło systemowe, nie dowodzi fizycznego naciśnięcia przycisku Samsunga.

```powershell
$adb = '.\.local\sdk\platform-tools\adb.exe'
& $adb -s emulator-5580 shell input keyevent KEYCODE_ASSIST
& $adb -s emulator-5580 shell cmd voiceinteraction show
& $adb -s emulator-5580 shell am start -a android.intent.action.ASSIST -n pl.accessos/.AssistantShortcut
& $adb -s emulator-5580 shell cmd voiceinteraction hide
```

Na każdym wejściu sprawdź odmowę przed zgodą, STOP podczas analizy i mowy, zmianę aplikacji, reakcję na blokadę i brak odtworzenia spóźnionej odpowiedzi. Porównaj obszar dotyku w zwykłej rozmowie, po zwinięciu i podczas autonomii. Przycisk STOP powinien pozostać dostępny mimo zmiany trybu.

## Odtwarzanie prób lokalnych

Z katalogu projektu, po skompilowaniu i instalacji zwykłego debug oraz Pracowni na 5580, użytkownik wybiera asystenta, włącza Live, zezwala na mikrofon i wybiera usługę „AccessOS • nawigacja próbna”. Sieć pozostaje wyłączona. Potrzebny jest zainstalowany lokalnie model qwen3-vl:8b w Ollama. Pośrednik nasłuchuje na pętli zwrotnej, wykorzystuje adb reverse i tymczasowe parowanie w prywatnym katalogu. Domyślna kontrola pośrednika odrzuca proces z mikrofonem PC. Próby na 5580 dotyczą syntetycznego wejścia. Nie uruchamiaj dwóch pośredników jednocześnie.

```powershell
# Pierwsza konsola. Poczekaj na READY local.
powershell.exe -NoProfile -File tools/AccessLive.ps1 -Mode local
# Druga konsola
. .\tools\Environment.ps1
.local\qa\Scripts\python.exe -I -B -X utf8 tools/PlayQA.py nowyA local
.local\qa\Scripts\python.exe -I -B -X utf8 tools/PlayQA.py nowyB local fresh
.local\qa\Scripts\python.exe -I -B -X utf8 tools/PlayQA.py nowyC local holdout
powershell.exe -NoProfile -File tools/AccessLive.ps1 -Mode stop
```

Warianty mock, invalid oraz delay są atrapami. Tryb pcm korzysta z istniejącego lokalnego pliku syntetycznego z poprzedniej sesji. Scenariusze tekstowe sprawdzają sumy plików wejścia i nie korzystają z mikrofonu. Model nie otrzymuje oczekiwanego identyfikatora. Testy powrotu potrzebują prawidłowo otwartej wcześniejszej wiadomości.

### Jednorazowy odczyt Gmaila na 5582

[GmailPixel.ps1](../tools/GmailPixel.ps1) przygotowuje osobny widoczny profil z Google Play. Tryby Start, Check i Offline dotyczą wyłącznie AccessOS_Gmail_QA. Nie kopiuj profilu ani danych logowania. Zapis sesji Google w userdata trwa także po zamknięciu okna. Konto służy wyłącznie do uzgodnionych prób. Nie podłączaj konta prywatnego. W trakcie dodawania konta wyłącz wszystkie usługi QA, nagrywanie i odczyt. Właściciel odpowiada za logowanie i zgodę na warunki usługi.

Specjalny wariant buduje polecenie `./gradlew.bat --offline -PgmailQa=true :app:assembleDebug`. Przed kolejnymi testami zwykłej wersji przebuduj ją bez flagi. Po synchronizacji testu uruchom `powershell.exe -NoProfile -File tools/GmailPixel.ps1 -Mode Offline`. Sprawdź konto testowe, aktywność pakietu systemowego Gmail, poprzednie ustawienia i aktualny zakres zgody. Za zgodą właściciela wybierz rolę asystenta i usługę „AccessOS • Gmail QA”, po czym otwórz folder z fikcyjnym tematem. Nie przyznawaj mikrofonu. Tryb `tools/AccessLive.ps1 -Mode gmail` uruchamia lokalny model i po READY gmail pozostawia 30 s na wywołanie `adb.exe -s emulator-5582 shell input keyevent KEYCODE_ASSIST`. Dane testowe są jednorazowe. Po zakończeniu przywróć ustawienia i sprawdź usunięcie parowania i przekierowania. Nie używaj PlayQA do rejestrowania kont. Szczegóły protokołu, ograniczenia i pierwsza ścieżka do edytora są w [ADR 0011](adr/0011-live.md). Zgoda na wysłaną wiadomość została wykorzystana.

## Galaxy S26 Ultra • Samsung Remote Test Lab

[Samsung wymienia Galaxy S26 Ultra](https://developer.samsung.com/remote-test-lab) i udostępnia [katalog Galaxy S](https://developer.samsung.com/remotetestlab/devices/125/galaxy-s). Podczas tej sesji koordynator widział 19 pozycji S26 Ultra i saldo 20 kredytów. Po rezerwacji przez właściciela przetestowano fizyczny UK02 w Staines. ADB potwierdził SM-S948B, Android 16, API 36, właściwość One UI 80500. [Wyniki i zrzuty](../dowody/0.4.0/README.md).

**Limity.** [Tabela Samsung Dev Spain z 2019 r.](https://www.europe-samsung.com/smsdev/Noticias/Detalle/remote_test_lab_el_servicio_para_testar_tus_apps_desde_cualquier_lugar/03088546-a117-47a4-a70d-d42f6b2f36d0) podawała 20 kredytów dziennie, 15 minut za kredyt i rezerwacje od 30 minut do 10 godzin. [Instrukcja Samsunga dla zegarków z 2023 r.](https://developer.samsung.com/sdp/blog/en/2023/11/16/testing-watch-faces-in-remote-test-lab-through-watch-face-studio) opisuje 10 kredytów do odebrania raz dziennie. [Komunikat z lipca 2026 r.](https://developer.samsung.com/sdp/news/en/2026/07/29/july-2026-samsung-dev-insight) potwierdza różne limity zależne od programu. Saldo 20 nie potwierdza bieżącego przydziału dziennego ani przelicznika dla S26 Ultra. Przed rezerwacją odczytaj aktualny koszt dla wybranego urządzenia i czasu w formularzu. Zalogowanie, regulamin, wybór i rezerwacja należą do właściciela.

### Przygotowanie RDB na Windows

[SamsungRdb.ps1](../tools/SamsungRdb.ps1) ma domyślnie lokalny tryb sprawdzenia. Rozpoznaje lokalną instalację ADB i obecność pliku w `.local/samsung-rdb/rdb.exe`. Suma SHA-256 służy wyłącznie do identyfikacji konkretnej kopii. Nie potwierdza jej pochodzenia. Po pobraniu klienta z panelu Samsunga kontrola wykryła ADB 1.0.41 i RDB. Klient nie miał podpisu Authenticode. Po próbie odłączono urządzenie i wyłączono klienta.

```powershell
powershell.exe -NoProfile -File tools/SamsungRdb.ps1 -Mode Check
```

1. Po rezerwacji przez właściciela użyj w oficjalnym kliencie opcji Remote Debug Bridge → Connect. Dopiero wtedy [instrukcja producenta](https://developer.samsung.com/remote-test-lab/blog/en/2022/07/13/connect-to-devices-on-remote-test-lab-using-rdb-in-android-studio) przewiduje pobranie ZIP. Rozpakuj go lokalnie i uruchom wersję Windows w czasie rezerwacji. Nie przesyłaj plików APK przy samym łączeniu.
2. Połącz klienta i zatwierdź wyłącznie bieżące debugowanie komputera po sprawdzeniu okna Androida. Jeśli sesja jest połączona, skopiuj wskazany przez RDB lokalny adres ADB. Nie wybieraj pierwszego urządzenia z listy. Kontrola `Inspect` akceptuje tylko jawny adres `127.0.0.1:port` lub `localhost:port` z ominięciem zarezerwowanych portów QA i sprawdza [brytyjski model SM-S948B](https://www.samsung.com/uk/support/model.SM-S948BZSGEUB/). Gdy klient używa innego formatu lub modelu, zatrzymaj próbę do wyjaśnienia.
3. Porównaj wynik z katalogiem i Ustawieniami telefonu. Pole `OneUiProperty` jest surowym opcjonalnym wskazaniem. Wersję One UI potwierdź w informacjach o oprogramowaniu. Zanotuj region, Androida, One UI oraz stan wyjściowy asystenta, dostępności i skrótów. Nie wpisuj prywatnych danych ani nie zmieniaj blokady urządzenia.

```powershell
$rtl = Read-Host 'Dokładny adres ADB z aktywnego RDB'
.\tools\SamsungRdb.ps1 -Mode Inspect -RdbSerial $rtl
```

### Plan testu dopiero po osobnej zgodzie na wysłanie APK

Poniższe czynności wymagają aktualnej rezerwacji, jednoznacznego potwierdzenia urządzenia i zgody właściciela na konkretne pakiety. Skrypt RDB nie realizuje ich automatycznie. Przed użyciem sprawdź lokalnie wersje, sumy SHA-256, podpisy i zawartość obu APK. Jeżeli pakiety już istnieją, przerwij próbę zamiast nadpisywać cudzą instalację. Przygotuj wariant bez danych prywatnych, parowania z kontem, zapisanych rozmów i kluczy.

```powershell
$adb = '.\.local\sdk\platform-tools\adb.exe'
& $adb -s $rtl install -t .\app\build\outputs\apk\debug\app-debug.apk
& $adb -s $rtl install -t .\fixture\build\outputs\apk\debug\fixture-debug.apk
& $adb -s $rtl shell am start -W -n pl.accessos/.MainActivity
```

Po każdym poleceniu sprawdź wynik. ADB służy tu wyłącznie przygotowaniu próby. Przejścia, wyszukiwanie i powrót w zadaniu wykonuje AccessOS. Odrębne [testy instrumentacyjne](https://developer.android.com/studio/test/command-line) wymagają zgody również na trzeci pakiet testowy. Uruchamiaj je tylko wtedy, gdy uprawnienia i ograniczenia laboratorium pozwalają na dany zestaw.

```powershell
& $adb -s $rtl install -t .\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
& $adb -s $rtl shell am instrument -w -e suites NavPolicyTest,NavEngineTest pl.accessos.test/pl.accessos.PilotChecks
```

Wspólny runner może dołączać inne kontrole Androida. Sprawdź jego bieżący skład przed startem. Do porównania flag wejścia wolno zebrać wyłącznie ograniczone komunikaty diagnostyczne aplikacji. Dla zatwierdzonego nagrania z danymi syntetycznymi upewnij się, że nie ma obcych powiadomień. Poniżej przykład [screenrecord](https://developer.android.com/tools/adb#screenrecord) bez dźwięku. W czasie rejestrowania przerwij nawigację przyciskiem STOP. Po pobraniu usuń w kliencie RTL tylko utworzony przez siebie film i potwierdź usunięcie.

```powershell
& $adb -s $rtl logcat -d -v raw AccessLive:I '*:S' | Select-String '^show flags=[0-9]+ trusted=(true|false)$'
$file = 'AccessOS-' + [guid]::NewGuid().ToString('N') + '.mp4'
& $adb -s $rtl shell screenrecord --time-limit 30 "/sdcard/Movies/$file"
& $adb -s $rtl pull "/sdcard/Movies/$file" ".local\$file"
```

| Obszar | Co trzeba sprawdzić w zatwierdzonej sesji RTL |
| --- | --- |
| Dźwięk | [Samsung opisuje strumień wyjściowy](https://developer.samsung.com/sdp/blog/en/2021/03/17/whats-new-in-remote-test-lab) z ograniczeniami i zgodą na przechwytywanie. Nie zakładaj synchronizacji z obrazem ani udostępnienia wejścia mikrofonowego. |
| Mikrofon i reakcja dotykowa | Nie ma potwierdzonej ścieżki podawania dźwięku z PC do fizycznego mikrofonu. Test słyszalności mowy człowieka i odczuwania wibracji wymaga osobnego badania w dłoni. Nie uruchamiaj nagrywania otoczenia laboratorium. |
| Klawisz boczny | [Samsung rozdziela dwuklik aplikacji lub funkcji od przytrzymania wywołującego asystenta](https://www.samsung.com/ca/support/mobile-devices/how-to-customize-the-side-button-with-new-features-on-your-galaxy-phone-and-tablet/). Sprawdź dostępne opcje Ustawienia → Funkcje zaawansowane → Przycisk boczny. Sam wybór aplikacji może otworzyć jej zwykłą aktywność. Na RTL wirtualny przycisk nie potwierdza rzeczywistego dwukliku ani działania przy wyłączonym ekranie. Bez przechwytywania POWER i zmian SOS. |
| TalkBack, usługi i okno | Jeśli regulamin i administrator pozwalają, użytkownik sam wybiera rolę i usługę testową. Zgodnie z ostatnią dyspozycją właściciela dalsze próby prowadź bez TalkBacka. Sprawdź STOP głosowo i dotykowo, sterowanie pod obwódką oraz reakcję na utratę uprawnień. Nie obchodź ograniczeń instalacji ani zarządzania telefonem. |
| Pośrednik | ADB wspiera [odwrotne przekierowanie](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/docs/user/adb.1.md#68). Dla osobnej próby sprawdź, czy RDB obsłuży `adb -s <adres> reverse --no-rebind localabstract:pl.accessos.bridge tcp:<port>`. Dopuszczalny jest tylko izolowany, jednorazowy pośrednik na `127.0.0.1`, bez kluczy, z uwierzytelnieniem sesji i syntetycznymi danymi. Inne aplikacje na tym telefonie mogą próbować połączyć się z gniazdem. RDB przenosi ruch poza PC. Brak obsługi przekierowania kończy ten wariant próby. Nie otwieraj publicznego portu. |

Przed końcem rezerwacji zatrzymaj sesję i przywróć ustawienia zmienione w teście. Usuń wyłącznie własne przekierowanie, zatwierdzone pakiety i pliki testowe. Następnie rozłącz RDB. [Samsung zaleca usunięcie własnych danych przed zwolnieniem urządzenia](https://developer.samsung.com/sdp/blog/en/2022/08/23/troubleshooting-common-issues-while-using-the-remote-test-lab-service). Nie uruchamiaj resetu fabrycznego. Wyniki na wirtualnym Pixelu, obrazie AOSP i prawdziwym urządzeniu RTL dokumentuj osobno.
