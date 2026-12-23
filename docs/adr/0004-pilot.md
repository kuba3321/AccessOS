# ADR 0004 • Lokalny pilot rozmowy i moment zatwierdzenia odpowiedzi

23 grudnia 2026 r. · przyjęte i sprawdzone w zakresie `0.3.0-local.1`. Zgoda właściciela obejmuje etap lokalny i testy emulatora. Obowiązują granice z [ADR 0001](0001-podzial.md), [ADR 0002](0002-glos.md) i [ADR 0003](0003-zrodla.md). Model, dostawca, chmura i użycie na Galaxy pozostają otwarte.

## Problem i kryteria

Użytkownik może przerwać list w połowie zdania, poprawić wypowiedź, zadać pytanie poboczne, poprosić o źródło, a potem wrócić do czytania. Odpowiedź zegara czekająca w kolejce w 0.2.0 trafiała do powtórzenia przed pierwszym dźwiękiem. Kryteriami są samodzielny powrót, brak spóźnionych operacji, pewne źródło, niezależny STOP, możliwość podmiany silników i odtworzenia usterki bez danych użytkownika.

## Wybór do pilota

1. [Session](../../app/src/main/java/pl/accessos/Session.kt) pozostaje koordynatorem na wątku UI. Identyfikator tury łączy zdarzenia. Numer operacji zmienia się także między kolejnymi zdaniami. Wyjście, utrata fokusu i zgłoszona zmiana wyjścia audio anulują operację i kontekst. STOP użytkownika zachowuje zakładkę, jeśli źródło jest aktualne. Wszystkie adaptery dostają osobną próbę anulowania. Ograniczony ślad w RAM przechowuje maksymalnie 96 zmian z czasem względnym, bez tekstów i wartości. Przy opuszczaniu sesji jest kasowany.
2. [ModelGateway](../../app/src/main/java/pl/accessos/Interpreter.kt) dostaje pełne końcowe brzmienie i [migawkę](../../app/src/main/java/pl/accessos/Turn.kt) obejmującą zakładkę, temat, numer okna i wersję. W APK jedynym planerem jest [LocalPlanner](../../app/src/main/java/pl/accessos/LocalPlanner.kt). To gramatyka ograniczona do kilku klas próśb. Nie ma mechanizmu uczenia ani wyboru dostawcy. Stary Interpreter i OfflineDemo umożliwiają regresję. Brak wyniku lub błąd nie powodują przełączenia interpretera. W Androidzie termin oczekiwania na decyzję wynosi 8 s. Adapter asynchroniczny musi oddawać sterowanie UI. Alarm nie wywłaszcza blokującego wywołania.
3. [Conversation](../../app/src/main/java/pl/accessos/Conversation.kt) obsługuje ruch w dokumencie, temat pytania oraz propozycję odpowiedzi. Znaczenie `A w gabinecie?` zależy od poprzedniego pomiaru lub nastawy. Po niedookreślonym pytaniu pokój można dopowiedzieć po odsłuchaniu prośby o doprecyzowanie. [DemoTools](../../app/src/main/java/pl/accessos/DemoTools.kt) ma zamknięty zbiór fikcyjnych danych i jawne reguły do jednego listu. Sprawdza źródło, wersję, obiekt, pozycję, pokój i rodzaj informacji. Dowód jest przygotowany ręcznie. To pozwala sprawdzić mechanikę odpowiedzi bez twierdzenia, że system umie analizować dowolny dokument. Nie istnieje ścieżka zapisu ani wysyłki.
4. [VoiceEngine](../../app/src/main/java/pl/accessos/VoiceEngine.kt) rozdziela mikrofon i odtwarzanie. Potwierdzeniem początku jest przejście głowicy odtwarzania za pierwszą próbkę powyżej progu, końca zaś znacznik końcowy. Dla rozmowy dopiero zakończenie odpowiedzi udostępnia ją do ponownego odtworzenia. Dla lektury jedno rozpoczęte zdanie może zostać powtórzone, a przesunięcie zakładki wymaga zakończenia. Rozróżnienie jest celowe. Zmiana znanej trasy, także między zdaniami, przerywa odtwarzanie. Gdy kolejne zdanie nie potwierdzi wcześniej ustalonej trasy przy początku sygnału, odtwarzacz przerywa pracę.
5. [HomeView](../../app/src/main/java/pl/accessos/HomeView.kt) utrzymuje odrębne przyciski i węzły dostępności STOP i Mów. STOP reaguje już w chwili dotknięcia przycisku. Ukryty węzeł odrzuca spóźnione kliknięcie. Powrót do Mów blokuje przypadkowe drugie dotknięcie na 320 ms. Po zgodzie na mikrofon potrzeba świeżego naciśnięcia. Wartość 320 ms jest hipotezą ergonomii do próby z użytkownikiem.

## Alternatywy

- Zapisanie do historii przy utworzeniu odpowiedzi pozwoliłoby przywołać nieodtworzone dane. Zapis przy początku nadal ujawniłby resztę przerwanej odpowiedzi. Wybieramy potwierdzony koniec. Przy przerwaniu ostatnią odpowiedzią może więc być wcześniejsza wypowiedź ukończona.
- Automatyczne wznowienie po dopytaniu utrudniłoby serię pytań. Wracamy po wyraźnym poleceniu. Przy utracie interpunkcji w „nie, od początku” prosimy o wybór.
- Rozbudowany graf agentów, płatne modele i pełny dupleks utrudniłyby odseparowanie usterek w lokalnym stanie, języku i torze audio. Zostawiamy jedno miejsce wyboru interpretera, osobne źródła i wymienny adapter głosowy. W tym etapie nie rozstrzygamy wyników przyszłych prób A/B.
- Zgoda na mikrofon jako automatyczne rozpoczęcie ułatwia pierwszy start, ale może otworzyć nasłuch po nieaktualnym żądaniu. Dodatkowe naciśnięcie z krótką wskazówką głosową ma tu pierwszeństwo.

## Dowody i ograniczenia

[Wyniki i odtworzenie](../../dowody/0.3.0-local.1/README.md) · [Recenzja sesji](../review/pilot-sesja.md) · [Kontrola narzędzi i głosu](../review/pilot-narzedzia.md) · [Świeże próby języka](../review/pilot-jezyk.md). Liczby u recenzentów pochodzą z kolejnych migawek. Ostateczne testy [pilota](../../app/src/test/java/pl/accessos/PilotTest.kt) uwzględniają również brak potwierdzenia wcześniej znanej trasy w nowym klipie. Pierwsze wyjście może być nieznane lub być głośnikiem. Weryfikacja reagująca po rozpoczęciu odtwarzania nie gwarantuje prywatności. Nie ma niezależnego sprzętowego STOP ani wyniku z TalkBackiem. Te ograniczenia wykluczają prywatne treści w tym pilocie.

## Kiedy wrócić do decyzji

Przed pierwszym zapytaniem do usługi zatwierdzić dane, retencję, region, wydatki, sterownik i sposób przerwania. Przed lekturą prywatną konieczna jest weryfikacja akustyczna i kontrola wyjść przed emisją na właściwym urządzeniu. Ponownie ocenić sterowanie przy utraconych intencjach, zmianie ASR, wydłużeniu tury, przejściu do pracy między aplikacjami albo zgłoszeniu trudności z ponownym naciśnięciem.
