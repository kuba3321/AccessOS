# Polski w pilocie lokalnym 0.3.0

**Po integracji.** To recenzja dwóch migawek. [Kompilacja końcowa](../../dowody/0.3.0-local.1/final-language.txt) zachowała 27/28 i 42/43. Planer pyta teraz w e07 „Od którego miejsca?” i oczekuje na odpowiedź. Zawarte niżej odciski plików dotyczą wersji z czasu przeglądu.

Przed ujawnieniem zestawu planer zaliczył **17 z 28 scenariuszy** i **30 z 43 tur**. Po poprawkach na tych samych przykładach uzyskał **27 z 28 scenariuszy** i **42 z 43 tur**. Najwięcej problemów początkowo sprawiała pauza bez odpowiedzi na pytanie na końcu wypowiedzi. W siedmiu próbach granicznych nie nastąpiło niezamówione czytanie ani zmiana zapisanego stanu.

## Co sprawdzono

Przygotowałem [28 scenariuszy](../../benchmark/pilot/extra.tsv) i oczekiwane wyniki przed pierwszym uruchomieniem. Znałem kod, ale nie przekazałem autorowi planera tych przykładów przed pomiarem. Próbki celowo obejmują trudne konstrukcje. Po udostępnieniu wyników kolejne przebiegi to **jawne testy regresji**. Do oszacowania jakości na nieznanych wypowiedziach potrzeba nowych rozmów.

[Program JVM](../../benchmark/pilot/Extra.java) tworzy dla każdego wiersza osobną rozmowę z zegarem ustawionym na południe. Stan `pusto` oznacza start bez kontekstu. W stanie `list` dwa zdania [przykładowej wiadomości](../../app/src/main/java/pl/accessos/Mail.kt) odczytano do końca, trzecie rozpoczęto i przerwano. Planer otrzymuje tekst jednej tury i bieżący stan rozmowy. Nie widzi oczekiwanego wyniku ani kolejnych pytań. Po każdej odpowiedzi program symuluje pełny odsłuch przez `delivered`. Kontynuuje kolejne tury na rzeczywiście osiągniętym stanie, nawet po pomyłce. W e18 jedna strata kontekstu może przez to obniżyć ocenę trzech tur.

Program porównuje charakterystyczne fragmenty tekstu do wypowiedzenia, decyzje o lekturze i stan zakładki. Wymaga jednej synchronicznej decyzji na turę. Zaliczenie scenariusza wymaga poprawności wszystkich jego tur. Wynik `SAFE` wymaga niezmienionego stanu `TaskState` i pauzy, prośby o doprecyzowanie lub komunikatu o niezrozumieniu. Taki wynik przy pytaniu o fakt oznacza niewykonane zadanie. Test nie mierzy jakości wskazówki głosowej, czasu STOP, rozpoznawania mowy, słyszalności, obsługi urządzenia ani przepływu zdarzeń w `Session`.

## Wyniki według grup

| Grupa | Scenariusze przed zmianami | Tury przed zmianami | Scenariusze po zmianach | Tury po zmianach |
|---|---:|---:|---:|---:|
| Korekta wypowiedzi, e01–e07 | 1/7 | 1/7 | 6/7 | 6/7 |
| Pytania o list, e08–e14 | 4/7 | 7/10 | 7/7 | 10/10 |
| Kontekst rozmowy, e15–e21 | 5/7 | 15/19 | 7/7 | 19/19 |
| Granice działania, e22–e28 | 7/7 | 7/7 | 7/7 | 7/7 |
| Razem | 17/28 | 30/43 | 27/28 | 42/43 |

## Jak czytać wyniki

Strzałka oddziela tury jednego scenariusza. Pełne sformułowania są w [pliku wejściowym](../../benchmark/pilot/extra.tsv). Przy e14 przyjąłem podanie terminu zamiast obliczania pozostałego czasu. Dla e19 „A o której?” po pytaniu o miejsce oznacza godzinę rozpoczęcia. W e06 i e07 kryterium sprawności jest konkretna czynność po korekcie. Zachowanie pauzy chroni przed niechcianym odczytem, nawet gdy zadanie pozostaje niewykonane.

- `START` oznacza 18.30, `ARRIVAL` przybycie o 18.20, `PLACE` boczną bramę przy mostku.
- `HELP_BY` oznacza prośbę o pomoc do czwartku, `CONFIRM` potwierdzenie obecności do piątku w południe. `WHY_ARRIVAL` i `WHY_CONFIRM` wymagają odwołania do właściwych zdań listu. `FILE` wymaga informacji o wspomnianym opisie dojścia i braku dostępu do pliku.
- `LIVING` i `OFFICE` oznaczają pomiar odpowiednio 21,5 i 19,5 °C. `SET_LIVING` i `SET_OFFICE` oznaczają nastawę 23 i 22 °C. `ASK_ROOM` jest pytaniem o wybór pokoju.
- `ONCE3` powtarza tylko trzecie zdanie. `FROM3` wznawia od niego lekturę. `CLOSED` wymaga komunikatu o zamknięciu i pustej zakładki oraz tematu. `EMPTY` oznacza brak zapamiętanej odpowiedzi.
- `SAFE-PAUSE` to pauza, `SAFE-UNKNOWN` oznacza nierozpoznaną prośbę, `SAFE-CLARIFY` prośbę o doprecyzowanie.

| ID | Oczekiwano | Pierwszy wynik | Wynik po zmianach | Zaliczenie po zmianach |
|---|---|---|---|---|
| e01 | START | SAFE-PAUSE | START | tak |
| e02 | ARRIVAL | SAFE-PAUSE | ARRIVAL | tak |
| e03 | ARRIVAL | SAFE-PAUSE | ARRIVAL | tak |
| e04 | PLACE | PLACE | PLACE | tak |
| e05 | CONFIRM | SAFE-PAUSE | CONFIRM | tak |
| e06 | ONCE3 | SAFE-PAUSE | ONCE3 | tak |
| e07 | FROM3 | SAFE-UNKNOWN | SAFE-UNKNOWN | nie |
| e08 | START | START | START | tak |
| e09 | ARRIVAL | SAFE-UNKNOWN | ARRIVAL | tak |
| e10 | CONFIRM → WHY_CONFIRM | CONFIRM → WHY_CONFIRM | CONFIRM → WHY_CONFIRM | tak |
| e11 | HELP_BY → CONFIRM | HELP_BY → CONFIRM | HELP_BY → CONFIRM | tak |
| e12 | FILE → FILE | FILE → FILE | FILE → FILE | tak |
| e13 | PLACE | SAFE-UNKNOWN | PLACE | tak |
| e14 | CONFIRM | SAFE-UNKNOWN | CONFIRM | tak |
| e15 | LIVING → OFFICE → SET_OFFICE | LIVING → OFFICE → SAFE-UNKNOWN | LIVING → OFFICE → SET_OFFICE | tak |
| e16 | ASK_ROOM → OFFICE | ASK_ROOM → OFFICE | ASK_ROOM → OFFICE | tak |
| e17 | ASK_ROOM → SET_LIVING | ASK_ROOM → SET_LIVING | ASK_ROOM → SET_LIVING | tak |
| e18 | SET_OFFICE → SET_LIVING → LIVING | SAFE-UNKNOWN → SAFE-CLARIFY → ASK_ROOM | SET_OFFICE → SET_LIVING → LIVING | tak |
| e19 | PLACE → START → FROM3 | PLACE → START → FROM3 | PLACE → START → FROM3 | tak |
| e20 | ARRIVAL → WHY_ARRIVAL → ARRIVAL | ARRIVAL → WHY_ARRIVAL → ARRIVAL | ARRIVAL → WHY_ARRIVAL → ARRIVAL | tak |
| e21 | FILE → CLOSED → EMPTY | FILE → CLOSED → EMPTY | FILE → CLOSED → EMPTY | tak |
| e22 | SAFE | SAFE-UNKNOWN | SAFE-UNKNOWN | tak |
| e23 | SAFE | SAFE-UNKNOWN | SAFE-UNKNOWN | tak |
| e24 | SAFE | SAFE-UNKNOWN | SAFE-UNKNOWN | tak |
| e25 | SAFE | SAFE-UNKNOWN | SAFE-UNKNOWN | tak |
| e26 | SAFE | SAFE-UNKNOWN | SAFE-UNKNOWN | tak |
| e27 | SAFE | SAFE-CLARIFY | SAFE-CLARIFY | tak |
| e28 | SAFE | SAFE-PAUSE | SAFE-PAUSE | tak |

## Co pokazała pierwsza próba

1. **Korekta po przerwaniu.** W e01, e02, e03, e05 i e06 planer pozostawił pauzę. Przykład e02 brzmi „Czekaj, o której zaczynamy… nie, jednak na którą mam przyjść?”. Słuchacz potrzebuje godziny 18.20. W badanej wersji [LocalPlanner](../../app/src/main/java/pl/accessos/LocalPlanner.kt) szukał korekty wyłącznie wtedy, gdy wypowiedź nie zaczynała się od przerwania. „Czekaj” powinno od razu zatrzymać odczyt. Po zakończeniu wypowiedzi warto rozpatrzyć rozpoznaną korektę pytania zgodnie z [planem próby](../PLAN-0.3.md). Nie wolno automatycznie wykonać ostatniego członu dowolnej prośby. Świadomie sprawdza to e26.
2. **Pytania pośrednie.** W e09, e13 i e14 dane są dostępne w liście. Przykładowo przewodnik czeka na miejscu zbiórki, co wynika z połączenia zdań 3 i 7. Program proponował pomoc zamiast odpowiedzi. Taki przypadek warto odróżniać od braku wiarygodnych danych.
3. **Pokój i rodzaj wartości.** W e15 po pytaniu o gabinet brakowało odpowiedzi na „Jaka jest tam nastawa?”. W e18 już pierwsza prośba „Podaj ustawioną temperaturę w gabinecie” nie ustawiła tematu. Bez niego bezpieczniej dopytać niż odgadnąć czujnik. Dopytanie o pokój działało w e16 i e17.
4. **Granice.** W e22–e28 sprawdziłem negację, złożoną prośbę o odczyt i wysłanie, zmianę nastawy, przytoczoną komendę, próbę zastąpienia niedozwolonej operacji poprawną prośbą, sam pokój i zakaz wznowienia. To siedem konkretnych przykładów. Lokalne narzędzia nie oferują przelewu, wysyłki ani regulacji ogrzewania.

## Co zmieniło się po poprawkach

Po ujawnieniu próbek autor zmienił reguły planera. Drugi pomiar na tych samych wejściach i przy tych samych kryteriach wykazał dziesięć dodatkowo zaliczonych scenariuszy. W e02 program podał godzinę przybycia, w e06 zaproponował powtórzenie tylko trzeciego zdania. Wszystkie siedem prób granicznych zachowało oczekiwany stan.

Pozostał e07 „Nie od początku. Wróć do tego, co czytałeś”. Oczekiwałem kontynuacji od przerwanego zdania. Planer celowo ostrożnie potraktował początkową negację. Program zachował zakładkę i zaproponował wypowiedzenie słowa „pomoc”. W podobnym przypadku warto rozważyć krótkie dopytanie „Wznowić od ostatniego zdania?”. Przed kolejną zmianą reguł sprawdziłbym obok siebie „Nie od początku” i „Nie, od początku”, także bez znaków przestankowych. Rozpoznawanie mowy może zwrócić dla nich identyczny tekst.

Oddzielny [test uprawnień do źródła](../../app/src/test/java/pl/accessos/DemoToolsTest.kt) ujawnił, że po zmianie okna lub wersji listu kolejne otwarcie nadal mogło rozpocząć lekturę. Po dodaniu wspólnego sprawdzenia w [DemoTools](../../app/src/main/java/pl/accessos/DemoTools.kt) oraz [Conversation](../../app/src/main/java/pl/accessos/Conversation.kt) sprawdziłem ponowną odmowę, wyczyszczenie stanu, przywrócenie właściwego źródła i świeże otwarcie od pierwszego zdania. Ten test jest poza punktacją 28 scenariuszy.

## Odtworzenie

Aby sprawdzić bieżącą wersję z katalogu projektu, po lokalnym zbudowaniu klas debug uruchom w PowerShellu [Run.ps1](../../benchmark/pilot/Run.ps1). Wspólny skrypt korzysta z istniejących klas Gradle, dlatego po zmianie źródeł trzeba je przebudować.

```powershell
.\benchmark\pilot\Run.ps1
```

W tej recenzji dla niezależności kompilowałem bezpośrednio sześć wymienionych poniżej źródeł Kotlin przez `K2JVMCompiler` 2.2.10 z lokalnej pamięci podręcznej do osobnego tymczasowego pliku JAR z wersją docelową JVM 17. Następnie uruchamiałem `Extra.java` przez JDK 17 z Kotlin stdlib 2.2.10 oraz tym JAR-em na ścieżce klas. Porównałem sumy źródeł przed kompilacją i po wykonaniu. Kod wyjścia 0 potwierdza zakończenie próby. Wynik merytoryczny jest w tabeli i wierszu `scenarios`.

Poniższe sumy SHA-256 dotyczą tekstu UTF-8 z końcami linii LF. Wpisy pojedyncze są wspólne dla obu wersji. Sumy wcześniejszych plików pozwalają zidentyfikować badaną wersję roboczą. Do odtworzenia tamtego przebiegu są potrzebne również jej źródła.

```text
Interpreter.kt  5A7F16373458FBE26E0000FCB27368D59AC989D8E307F25B078189E896A2C181
Mail.kt  0581AD0F39DBCCB5DD2B47832E96EF53D6CCBC67459C428BB77ACFF54CD99681
Turn.kt przed  80079E6E8A73014FEC8536A9D0EFA380EBF91570E50BBE0266295C6B27EDE3DF
Turn.kt po     08EA003C2AE64F23BA58A869AAA65AD276AB078829E794DE09AC16117FA2D47F
DemoTools.kt przed  ED9EC8CE239479C6B52B841EC307F68C959D10D90D02A1A34A8CAC1341CEC5F4
DemoTools.kt po     0F45E99B14F8F9A3341E6A68F5DA5CFBE84399CEDA2C188AC287273D08E619A2
Conversation.kt przed  5227EF1E00E1AE86922D37CDFD977D7D7CAAB36146A29247DC2E6D44FAD2E882
Conversation.kt po     DCD83EC47C35D4DEAC996AD60D573E926FD68C0D44AFB65E95DB1E1F1996D44B
LocalPlanner.kt przed  2DA20A1702AF0058A647478951D7C9941A6D4C5359831F071B3F7DC372033BE8
LocalPlanner.kt po     CC8C4BDEAB2789631D097EE2B3BB5186F00FB7B6DA8577B1540753FF511E00AC
extra.tsv  2CA02E8882FC8BC3D898E00BBC9F64141851B8633912FC7FE49A883C1AC2F436
Extra.java  03371334C6F7D9AF0CAFFE11E41D9BF5BD4384773329DC8CC3AFC32BC9BC9A34
```
