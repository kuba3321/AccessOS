# Wdrożenie 0.9.6 · Warszawa · 26 grudnia 2026

**Wynik potwierdzony o 13.27 i ponownie o 13.44 czasu polskiego.** Usługa mila w projekcie example-project, region europe-central2, kieruje 100% ruchu do `revision-example`. Rewizja gotowa, bez dodatkowych adresów kontrolnych. Poprzednio 100% ruchu otrzymywała [revision-example](Deploy081.md). Właściciel zatwierdził kontrolowaną aktualizację i przygotowanie bezpiecznego wycofania w istniejącej infrastrukturze. Nowe parowanie telefonu, prywatne konta i próby z modelami pozostają poza tym zakresem.

## Łańcuch pochodzenia

| Materiał | Podstawa | Cloud Build | Obraz w dotychczasowym repozytorium mila-runtime/mila |
| --- | --- | --- | --- |
| Awaryjna revision-example, gotowa, 0% | refs/accessos/revoke081 · 65040c14f483304afeac2ac5a990746191496792 | build-example | sha256:a1acb4998f7a9394b92b00813a447ea14b761ff5907416a25edb06ed61035d1b |
| Główna revision-example, gotowa, 100% | refs/accessos/control096 · 167513333b488093a009b1f2c1b6d33508b61d3a | build-example | sha256:4310b946130a4ac48380e3ce0e5a0100071ca5909e5b9432e21849b0fe60a10e |

- [Paczka wydania](../dowody/0.9.6/README.md) miała SHA-256 `FDB7C977284AC7576026EC4F02FD0E313D81666137CA509BCF35BC1F7B699BE6`. Sprawdzono CRC, nazwy, oba manifesty i 18 plików. Zgodność z katalogiem produkcyjnym bajtowa, z Git po ujednoliceniu końców linii. Do budowy użyto oryginalnych bajtów ZIP przepakowanych do tar.gz. Wariant awaryjny wyodrębniono bezpośrednio z jego źródeł Git. Żadnego APK, danych rejestru, testów, plików właściciela ani całego katalogu roboczego.
- SHA-256 archiwów wejściowych porównano z danymi pochodzenia obu kompilacji Cloud Build. Awaryjne `231af0da151aa947e5dd099fda24422b1ca61e37c5fda07e79ce29381d1e179c`. Główne `fd606e70a9aabc48c6c4107d4fdc433b90ce6373bd651ed29f18b76d409df385`. Obrazy przypięto po skrócie. Budowa przez mila-build, ten sam magazyn źródeł i rejestr obrazów.
- Porównano specyfikacje kontenerów i rewizji z pominięciem wyłącznie obrazu. Zachowano konto mila-runtime, 1 CPU, 512 MiB, współbieżność 4, limit czasu 200 s, port 8080 i maksymalnie jedną instancję. Identyczny stan polityki IAM usługi i ustawienia kontroli wywołań. Publiczny adres wymaga ochrony aplikacyjnej. Zachowano trzy odwołania do wersji 1 sekretów. Nie pobierano wartości sekretów. Bez zmian modeli, odbiorcy, głosów, regionów i parametrów retencji.

## Przebieg i dowody

1. Przed przejściem sprawdzono brak aktywnej pracy, ważnego zaproszenia i bieżącej sesji deweloperskiej w rejestrze. W odczytanym oknie 10 minut nie było innych zakończonych żądań usługi poza kontrolnymi. Liczniki i dane rejestru nie uległy zmianie. To pośrednie potwierdzenie braku aktywności, bez podglądu prywatnych sesji.
2. Lokalnie 84/84 ukierunkowanych kontroli Node na wersji źródłowej kandydata. Zastępczy dostawcy i rejestr w pamięci. Sprawdzono stare parowania, wybór i separację zakresów, Reader, kontekst 93, ograniczenia 82, sekwencję odczytu, ponowienie, odwołanie właściwej generacji, rozliczenie spóźnionego skutku, zamknięcie Scribe, odrzucenie kolejnych ramek i niezgodne poświadczenia. Polecenie z katalogu projektu podano poniżej.
3. [Rewizje bez ruchu](https://docs.cloud.google.com/run/docs/rollouts-rollbacks-traffic-migration) uruchomiono kolejno pod tymczasowymi adresami. Awaryjną zweryfikowano i zdjęto jej znacznik. Nową sprawdzono przy 100% ruchu na 081. Przed zmianą ponownie sprawdzono obrazy, gotowość, ruch, konfigurację i stan rejestru. Jednym poleceniem skierowano 100% ruchu na 096 i usunięto znacznik kontrolny.
4. Na obu adresach kontrolnych oraz na adresie głównym po przełączeniu GET /v1/voices, GET /v1/sessions, POST /v2/turn i POST /v2/resume bez autoryzacji zwróciły 401. Próba parowania z syntetycznym wejściem i niezgodnym odbiorcą zwróciła 412 oraz qwen-sg, przed użyciem rejestru. Wszystkie odpowiedzi miały puste ciało. W zagregowanych statusach 12 odmów 401 i 3 odmowy 412, bez 5xx. Odmowa 401 poprzedza rozpoznanie trasy. Nie potwierdza sama w sobie działania Reader.
5. W chmurze nie wymieniano parowania i nie inicjowano rozmowy. Pełne pozytywne uzgodnienie 96, odwołanie działającej transmisji na Cloud Run oraz praktyczny odbiór aplikacji i modelu pozostają do kontrolowanej próby po osobnej zgodzie. Nie wykonywano rzeczywistego cofnięcia ruchu.

```powershell
node --test --test-concurrency=1 backend42/resume96.test.mjs backend42/session90.test.mjs backend42/ledger.test.mjs backend42/orchestration71.test.mjs backend42/server.test.mjs backend42/context93.test.mjs backend42/paths82.test.mjs
```

## Koszty i limity

Skrót logicznej zawartości trwałego rejestru przed i po był identyczny. Dzienny wpis dotyczył 25 grudnia, nie jest pomiarem dnia 26 grudnia. W grudniu 357/6000 tur, 1755/300 000 znaków, 1380/72 000 sekund. Zapisany koszt modelu 0,3722931 USD, rezerwacja 0,00510038 USD, trzy dawne braki rozliczenia zachowane. Głos według stawek rejestru około 0,154535 USD. Bez zwiększenia limitów 0,60 USD dla modelu i 0,4600032 USD dla głosu. Limity dzienne 300 tur, 30 000 znaków i 7200 s. Zachowano 18 kroków i 0,04 USD na zadanie.

**Wniosek dla 0.10.x.** W chwili kontroli arytmetyczny zapas modelu po rezerwacji wynosił 0,22260652 USD, a zapas wspólnego budżetu głosu 0,30546864 USD. Zgodnie z [licznikiem](../backend42/ledger.mjs) przy obecnych wagach 40 000 i 61 112 nanoUSD odpowiada to najwyżej 7636 dodatkowym znakom samej syntezy albo 4998 sekundom samego rozpoznawania, o ile nie ma innego ruchu. Wartości się nie sumują. To limity ochronne aplikacji, nie stan kredytów dostawcy. Odczyty prywatne pozostawić domyślnie lokalne. Rewizja kosztów przed użyciem codziennym i wcześniej, jeśli odmowa ograniczy pilota.

Nie zlecono żadnych dodatkowych wywołań AI, STT lub TTS. Dwa istniejące procesy Cloud Build trwały 18,17 i 18,98 s od startu do końca. Przy [stawce przykładowej](https://cloud.google.com/build/pricing) 0,006 USD/min dla e2-standard-2 daje to ok. 0,0037 USD za sam czas budowy przed darmową pulą i ewentualnym zaokrągleniem. Nie potwierdzono klasy rozliczeniowej ani faktury. Dodatkowo możliwe opłaty za czas uruchomienia, istniejące magazyny źródeł i obrazów, odczyty, operacje i ruch. Nie uruchomiono nowej usługi ani abonamentu.

## Wycofanie tylko z zachowaniem bezpieczeństwa

Zachować stan rejestru, kwoty i odwołania. Nie przywracać starego obiektu. Nie kierować ruchu automatycznie do 081. Wstrzymać nowe sesje i zaproszenia, zakończyć strumienie, sprawdzić oczekujące operacje oraz odwołać dokładne zagrożone generacje według [procedury](Server096.md#wycofanie-i-starsze-sesje). Utrata odpowiedzi lub konflikt wymaga ponownego odczytu. Odmowa na starszej wersji nie usuwa przydzielonych praw. Nie przełączać przy niepewności co do bezpieczeństwa.

Przed awaryjnym użyciem potwierdzić gotowość, skrót obrazu, tożsamość usługi i zgodność rejestru wariantu 65040c1. Ten wariant zachowuje mechanizm odwołań 90. Nie obsługuje 82, 93 i 96. Klient 96 powinien utracić dostęp do chronionej funkcji. Zakaz automatycznego obniżenia protokołu, wymiany parowania i wznawiania operacji. Po spełnieniu powyższych warunków autoryzowany operator może wykonać poniższe polecenie, po czym musi sprawdzić ruch, odmowy i zgodność rejestru.

```powershell
gcloud.cmd run services update-traffic mila --project=example-project --region=europe-central2 --to-revisions=revision-example=100
```
