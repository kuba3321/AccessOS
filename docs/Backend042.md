# AccessOS 0.4.4 • serwer rozmowy bez komputera

**0.4.5-voice.2** · [Wdrożenie i próby](../dowody/0.4.5-voice.2/README.md). Pilot z Cloud Run w Warszawie, Qwen International i ElevenLabs Flash v2.5. Dostępne głosy to Elara, Hekate i Lira. Starsze opisy pracy lokalnej i oczekiwania na wdrożenie dotyczą wcześniejszych buildów. Nie zmieniaj abonamentu ani nie wysyłaj prywatnych danych w testach.

> Archiwalna ścieżka v1. Od 0.4.5 obowiązuje [kontrakt v2](Cloud045.md). Pakiet wdrożeniowy zawiera sześć plików, w tym plan.mjs. W rozmowie online także diagnostyka wymaga modelu.

## Powiązanie prywatnego pilota

Bez parametru `MilaOrigin` [skrypt pilota](../tools/PrivatePilot.ps1) tworzy prywatny APK do pracy lokalnej. Po wdrożeniu kontrolnym sprawdź przydzielony adres HTTPS w Cloud Run. Zbuduj aktualizację za pomocą tego skryptu z parametrem `-MilaOrigin` równym dokładnemu adresowi usługi w domenie run.app, bez ścieżki i ukośnika na końcu. Ten adres jest publiczny. Nie przekazuj w parametrze tokenów, kodu ani kluczy. Dla tej samej instalacji zachowaj podpis. Inny host, przekierowanie lub błąd kodu nie mogą spowodować zapisu profilu. Wersja QA dopuszcza wyłącznie transport podany przez test. Przed pierwszym rzeczywistym zapytaniem oceń koszt, zakres zgody i sposób wyłączenia dostępu.

Na telefonie nowe lokalne diagnozy omijają transport i nie zapisują się w historii kolejnych pytań. Współdzielony kontrakt serwera zna 12 dodatkowych pól. Model może wnioskować o odczyt mieszczący się w zakresie prośby. Klient niezależnie sprawdza pytanie, realizuje wyłącznie odczyt i lokalnie odtwarza komunikat. Filtr treści serwera służy do ograniczenia niepotwierdzonych wypowiedzi. Nie gwarantuje prawdziwości dowolnej tekstowej odpowiedzi. Poniższe starsze instrukcje opisują także tryb po przyszłym aktywowaniu dostawców.

## Sprawdzenie połączenia bez płatnych wywołań

Pierwsze uruchomienie służy wyłącznie sprawdzeniu adresu i kodu. Ustaw jawnie `MAX_TURNS=0` oraz `MAX_SPEECH_CHARS=0` i przekaż tylko skrót kodu urządzenia w `DEVICE_TOKEN_SHA256`. Pominięcie limitu znaków w tym trybie również oznacza zero. Obecność zmiennej `QWEN_API_KEY` lub `ELEVENLABS_API_KEY`, nawet pustej, albo dodatni limit syntezy zatrzyma start. Konto tej wersji usługi potrzebuje dostępu jedynie do skrótu kodu.

Po poprawnym kodzie `GET /v1/voices` zwraca 200, nagłówek `X-Mila-Mode: check` i tylko `{"voices":["local"]}`. Telefon może potwierdzić dostęp i pozostawić rozmowę lokalną. Nagłówka nie ma w zwykłym trybie. Brak lub błąd kodu daje 401. Po udanym uwierzytelnieniu obie trasy POST zwracają puste 403 jeszcze przed parsowaniem treści. Do sprawdzenia połączenia używaj tylko GET. Tryb nie wymaga mikrofonu ani wysłania pytania. Po błędzie można poprawić adres lub kod i ponowić próbę samodzielnie.

W [teście lokalnym](../backend42/server.test.mjs) dwa jednoczesne procesy Node 24.15.0 oraz trzeci po zmianie kodu i ponownym uruchomieniu nasłuchiwały wyłącznie na pętli zwrotnej. Każda próba wyjścia przez `fetch` przerwałaby proces. Sprawdzono katalog, odmowę obu POST i odrzucenie starego kodu po zmianie skrótu. Dodatnie limity zwykłego trybu nadal odnawiają się przy restarcie i dotyczą każdego procesu oddzielnie. Odcięcie po zmianie kodu wymaga zatrzymania ruchu do poprzednich instancji.

## Stan pilota 0.4.2

**Stan 24 grudnia 2026.** Zakończyliśmy [dziesięć prób tekstowych Qwena](../dowody/0.4.2/README.md) bez telefonu. właściciel zatwierdził pierwsze wdrożenie w Warszawie po potwierdzeniu rozliczeń, w tym przesłanie pięciu plików serwera, klucza Qwen i skrótu kodu telefonu do Secret Managera oraz dostęp przez HTTPS z kodem. Klucz i skrót przekazujemy oddzielnie od źródeł. Zgoda nie obejmuje nowych pytań do Qwena ani danych taty. Czekamy na logowanie właściciela. Samo zbudowanie APK nie tworzy usługi. Publikacja, koszt, lokalizacja przetwarzania i retencja dla każdego odbiorcy wymagają osobnej decyzji właściciela. W tej części prac nie utworzono kont, poświadczeń, obrazu kontenera ani wdrożenia. Model i regiony są propozycją konfiguracji.

## Co usłyszy użytkownik

Po skonfigurowaniu usługi właściciel może wyłączyć PC. Telefon potrzebuje internetu do rozmowy z Qwenem. Przed rozmową Mila wymienia odbiorców. Dopiero naciśnięcie „Mów” po całym komunikacie uruchamia mikrofon. Przykładowe zadanie to pytanie „Ile mam baterii?”, potem „A czy się ładuje?”. Android rozpoznaje polską mowę lokalnie i sam odczytuje właściwą wartość. Do Qwena w historii wraca nazwa odczytu, np. `[battery]`. Odmowę, zmianę głosu i koniec obsługuje telefon.

STOP ma działać od razu na telefonie, również bez połączenia. Unieważnia turę, zatrzymuje mikrofon i dźwięk oraz zamyka połączenia. Przy błędzie Mila informuje o braku wyniku po polsku, a po zamknięciu można ją wywołać ponownie. Nie ponawiamy płatnej próby w tle. Pierwsze zdanie mogło już wybrzmieć przed awarią. Ukończenie po stronie serwera nie dowodzi odsłuchu ani wykonania odczytu. Przerwanie nie cofa przekazanych danych ani kosztu.

## Granice danych

| Odbiorca | Co dostaje | Ograniczenia |
| --- | --- | --- |
| Własny serwer Cloud Run | Token urządzenia w nagłówku, treść bieżącego pytania, do 6 par historii i dostępne skróty głosów. Osobno tekst do głosu zewnętrznego, jeżeli został wybrany | Serwer przetwarza treść żądania w pamięci, bez historii na dysku, treści w logach i prywatnych wartości w adresach. Operator infrastruktury obsługuje TLS i może rejestrować metadane żądań. |
| QwenCloud | Tekst pytania, instrukcja, krótka historia zawierająca wypowiedzi użytkownika i ogólne odpowiedzi lub nazwę odczytu, dostępne skróty głosów | Żadnych nagrań, zrzutów, lokalnych wyników systemowych ani kluczy telefonu. Treść wypowiedzi może sama zawierać dane prywatne. Nie podawaj haseł ani danych kont. |
| ElevenLabs po odrębnej zgodzie | Tekst do syntezy, **także rzeczywisty wynik odczytu urządzenia**, oznaczenie głosu, model i język | Lokalna Justyna nie potrzebuje tego przekazania. Użycie zewnętrznego głosu wymaga zgody, konfiguracji i dostępnej próbki. |

Ustal i ogranicz dostęp i retencję [logów Cloud Run](https://docs.cloud.google.com/run/docs/logging), także logów żądań z platformy. Nie dodawaj tekstów, identyfikatorów użytkownika, nagłówków ani ciał do diagnostyki. Odróżniaj pamięć aplikacji od zasad dostawcy. [QwenCloud opisuje przetwarzanie wejścia i wyjścia w pamięci oraz pozostawienie metadanych rozliczeniowych](https://docs.qwencloud.com/developer-guides/run-and-scale/safety). Korzystamy z Chat Completions, bez zdalnego identyfikatora rozmowy. Przed uruchomieniem potwierdź aktualne zasady, w tym pamięć podręczną modelu i [lokalizację danych](https://docs.qwencloud.com/developer-guides/security-compliance/data-security).

## Kontrakt jednej instalacji

[Serwer Node](../backend42/server.mjs) wymaga na każdej trasie nagłówka `Authorization: Bearer <kod>`. Jeden losowy token na urządzenie i jedną usługę. Kod ma 32 losowe bajty zapisane jako 43 znaki base64url bez dopełnienia. Serwer porównuje w stałym czasie SHA-256 **z tekstu ASCII kodu**, zapisany w konfiguracji jako 64 małe cyfry szesnastkowe. Nie przyjmuje tokenu atrapy.

- `GET /v1/voices` zwraca JSON z tablicą `voices`. Pierwszy jest `local`, pozostałe to wyłącznie skonfigurowane identyfikatory spośród `ada`, `ewa`, `iga`, `ola`, `zosia`. Nie uruchamia modelu ani syntezy. To sprawdzenie dostępu i konfiguracji, bez potwierdzenia stanu kont dostawców.
- `POST /v1/turn` przyjmuje obiekt JSON z polami `text`, `history`, `voices`. Tekst i każde `user` do 500 jednostek UTF-16. Historia do 6 par `user`, `answer`, odpowiedź do 900. Dozwolone nazwy odczytów w historii to `[battery]`, `[charging]`, `[storage]`, `[date]`, `[time]`, `[model]`, `[android]`. Głosy do wyboru są częścią wspólną list urządzenia i serwera.
- Odpowiedź `application/x-ndjson` zawiera do czterech pełnych zdań `{"type":"say","text":"..." }` do 450 jednostek każde i 900 łącznie ze spacjami. Zamiast zdań może zawierać pojedyncze `{"type":"read","field":"battery"}`, `{"type":"voice","id":"ola"}`, `{"type":"end"}` lub `{"type":"refuse"}`. Poprawny koniec to osobny wiersz `{"type":"done"}` i koniec strumienia. Telefon sprawdza jeszcze zgodność polecenia z pytaniem. Dopiero po odtworzeniu całej odpowiedzi uzupełnia historię.
- `POST /v1/speech` przyjmuje `voice` oraz `text` do 450 jednostek. [Adapter głosu](../backend42/eleven.mjs) zwraca `audio/pcm`, mono, 24 000 Hz, liczby 16-bitowe ze znakiem w kolejności little-endian. Maksymalnie 60 sekund sygnału, 2 880 000 bajtów.
- Oba POST wymagają `application/json`, UTF-8, maksymalnie 65 536 bajtów. Kody błędów to 400 dla złego formatu, 401 dla braku dostępu, 403 dla wyłączonej operacji w trybie kontroli, 404 dla obcej trasy, 413 dla za dużej treści, 429 dla limitu, 502 dla awarii dostawcy, 504 dla przekroczenia czasu. Po rozpoczęciu wyjścia serwer zrywa błędny strumień. Telefon powinien odrzucić niepełną turę.
- Po wykrytym rozłączeniu serwer anuluje pracę. Lokalnie sprawdzono przerwanie podczas wysyłania części żądania, oczekiwania na odpowiedź i po pierwszym pakiecie. Rozłączenie w trakcie przesyłania niepełnego żądania pozostawia limit do wykorzystania. Przerwanie po starcie wywołania zużywa przydział. Przenoszenie przerwania przez [pośredników HTTP](https://docs.cloud.google.com/apis/docs/http) i TLS wymaga pomiaru na wdrożonej usłudze. Ograniczenie czasu działa również bez sygnału rozłączenia.

W 0.4.3 [testy na podstawionych strumieniach SSE](../backend42/qwen.test.mjs) sprawdzają m.in. pytanie „Która jest?”. Adapter blokuje podaną przez model godzinę, także zapisaną słownie i zakończoną pytajnikiem. Może przekazać `read/time`. Wartość odczytuje telefon po własnej weryfikacji. Pytanie „Co to jest tęcza?”, negacja, cytat lub sama historia nie pozwalają na `end`. Odmowa pozostawia na telefonie standardowe ramki `refuse` i `done`. Tylko metryki serwera rozróżniają odmowę modelu (`model`), brak zgodnego źródła (`source`), podejrzane twierdzenie (`claim`) i nieuzasadnione zakończenie (`end`). Filtr korzysta ze słów wskazujących źródło. Może nadmiernie ograniczyć rozmowę i nie rozstrzyga, który z kilku wspomnianych odczytów obowiązuje po korekcie. Ostateczne sprawdzenie należy do telefonu.

[Adapter Qwen](../backend42/qwen.mjs) używa jednej propozycji w [ścisłym JSON Schema](https://docs.qwencloud.com/developer-guides/text-generation/structured-output) oraz [strumienia SSE](https://docs.qwencloud.com/developer-guides/run-and-scale/streaming). Wysyła całe pytanie z korektą. Pierwsze kompletne dozwolone zdanie może wrócić przed końcem generacji. Komendę zwraca dopiero po sprawdzeniu formatu, `stop`, rozliczenia i `[DONE]`. Odmowa lub błąd zamyka nieprawidłową ścieżkę bez zmiany modelu. Żadne narzędzia wykonawcze, ekrany, wyszukiwanie ani konta nie są podłączone. Kontrola słów w odpowiedzi i historii jest heurystyką. Może błędnie zablokować zwykłą wypowiedź lub przepuścić zmyślenie. Nie jest dowodem poprawności językowej ani anonimizacji.

## Wybór modelu i koszt

Punktem startowym jest [qwen3.8-flash](https://docs.qwencloud.com/models/qwen3-8-flash) z wyłączonym myśleniem i limitem 384 tokenów odpowiedzi. Ma jednolity próg cenowy i obsługuje wybrany schemat. [Referencja API](https://docs.qwencloud.com/api-reference/chat/openai-chat) dopuszcza odchylenie o 10 tokenów. Adres `https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions` obsługuje oba zakresy wdrożenia. **Sprawdź w panelu, że klucz należy do International.** Zmienna konfiguracyjna i adres nie są dowodem. [Singapur przyjmuje żądanie, International może obliczać poza Singapurem, z wyłączeniem Chin kontynentalnych. Global dopuszcza także Chiny kontynentalne](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information).

[Ceny katalogowe w Singapurze dla International](https://docs.qwencloud.com/developer-guides/getting-started/model-prices) w USD, bez zniżek, podatków i założenia darmowej puli.

| Wariant tekstowy | Milion wejścia | Milion wyjścia | Przykład 1000 tokenów wejścia i 100 wyjścia |
| --- | ---: | ---: | ---: |
| qwen3.8-flash | 0,15 | 0,47 | 0,000197 USD |
| qwen3.7-flash do 32 tys. wejścia | 0,030 | 0,130 | 0,000043 USD |

Według [tabeli 249/A/NBP/2026 z 23 grudnia](https://rss.nbp.pl/kursy/TabRss.aspx?n=2026%2Fa%2F26a249) 1 USD to 4,1542 zł. Przy tym przeliczniku 1000 identycznych tur z powyższego przykładu kosztowałoby około **0,82 zł dla 3.8** lub **0,18 zł dla 3.7** za sam tekst.

Nie ma tu pomiaru jakości polszczyzny, tokenizacji konkretnej wypowiedzi ani wygranej któregoś modelu. Dolicz historię do każdej tury. Do kosztu całego zadania dolicz głos, [Cloud Run](https://cloud.google.com/run/pricing), transmisję oraz ewentualne opłaty za budowanie, obrazy, logi i sekrety. Koszt w PLN zależy od rzeczywistego kursu rozliczenia.

Proces pozwala równolegle na jedną turę i jedną syntezę, do 12 tur i 48 syntez w ruchomej minucie. Limity czasu to odpowiednio 20 i 30 s. `MAX_TURNS` i `MAX_SPEECH_CHARS` są oddzielnymi licznikami od uruchomienia procesu. Nieudana lub przerwana próba również zużywa przydział. **Restart lub nowa instancja odnawia liczniki.** [Limit instancji](https://docs.cloud.google.com/run/docs/configuring/max-instances) może być chwilowo przekroczony. Ustaw osobny budżet z [egzekwowaniem miesięcznego limitu dla Cloud Run](https://docs.cloud.google.com/billing/docs/how-to/budgets-spend-caps), jeśli jest dostępny. Działa z opóźnieniem i może zatrzymać inne usługi Cloud Run tego projektu. Zwykły alert sam nie odcina ruchu. Oddzielnie ogranicz konta dostawców. Dla dostępnej puli Qwen można wymagać [Free quota only](https://docs.qwencloud.com/developer-guides/getting-started/pricing). Przy wymaganiu ścisłej nieprzekraczalnej kwoty nie uruchamiaj płatnego wariantu bez dodatkowego uzgodnionego mechanizmu.

Metryki zawierają kategorię, wynik, czas od wejścia żądania do pierwszego pakietu i czas obsługi, osobno dla obu tras. P95 liczymy dopiero od 100 technicznie ukończonych odpowiedzi danej trasy, w oknie ostatnich 512 na proces. Odróżniaj ten czas od pierwszego dźwięku. Raport Qwen obejmuje tokeny i koszt katalogowy, `null` to brak znanego kosztu. Dla ElevenLabs zapisujemy długość żądania oraz opcjonalny `character-cost`. Nagłówek nie potwierdza kwoty rachunku.

## Lokalny odbiór bez płatnych połączeń

W katalogu projektu, Node 24.15.0 i Windows PowerShell 5.1. Serwer używa bibliotek wbudowanych. [Obsługa zakończenia i przerwania HTTP w Node 24](https://nodejs.org/docs/latest-v24.x/api/http.html).

```powershell
node --test backend42/*.test.mjs
node backend42/probe.mjs
powershell.exe -NoProfile -File backend42/IssueToken.ps1 -SelfTest
node backend42/stub.mjs 8042
```

Ostatnie polecenie uruchamia [atrapę](../backend42/stub.mjs) na `127.0.0.1:8042`. Kod QA to 43 litery A. Zatrzymaj ją Ctrl+C. Zwraca wyłącznie głos lokalny. Pytanie „A czy się ładuje?” prowadzi do `charging` tylko po `[battery]`. Pozostałe fikcyjne przypadki obejmują pytanie o godzinę, baterię, koniec rozmowy i dwa zdania oddzielone 350 ms. Nie dodawaj obsługi HTTP atrapy do aplikacji produkcyjnej.

[Próba samego modelu](../backend42/probe.mjs) domyślnie wypisuje plan bez sieci. Wyłącznie po osobnej zgodzie na koszt, dziesięć syntetycznych tekstów i retencję zatwierdzony launcher może wstrzyknąć do procesu `QWEN_API_KEY` i `QWEN_SCOPE=international`, a następnie uruchomić `node backend42/probe.mjs --approved`. Skrypt zakłada przed pierwszym żądaniem lokalny znacznik `.local/probe042.started`, bez ponowienia. Nie usuwaj go w celu powtórki. To blokada w konkretnej kopii projektu. Po pierwszym błędzie, braku rozliczenia, niezgodności lub osiągnięciu 0,01 USD kończy serię. Próg sprawdzany po odpowiedzi można przekroczyć. Zgodność z oczekiwaną decyzją modelu nie sprawdza jeszcze zgody telefonu na odczyt, głosu ani samodzielności użytkownika.

## Wdrożenie dopiero po zgodzie

1. Uzgodnij oddzielny projekt, region, administratora, limity, zakres danych i warunki każdego dostawcy. Przykładowy [region usługi](https://docs.cloud.google.com/run/docs/locations) to Warszawa `europe-central2`. Rozważyć trzeba koszty, opóźnienie po uśpieniu i trasę do Singapuru. Przed włączeniem ruchu ustal, jak przerwać dostęp bez telefonu.
2. Po zgodzie na wydanie kodu uruchom lokalnie `powershell.exe -NoProfile -File backend42/IssueToken.ps1 -Approved`. W [oknie wydawania](../backend42/IssueToken.ps1) wybierz „Wydaj token dla telefonu”. „Pokaż token” odsłania kod, a czytnik ekranu może go wypowiedzieć. Użyj prywatnego wyjścia audio. Kod wpisz tylko na telefonie. Do Secret Managera skopiuj wyłącznie skrót. Esc zamyka okno, które zamknie się też po pięciu minutach. Program czyści pola bez gwarancji wymazania wszystkich kopii z pamięci systemu. Nie wysyła kodu, nie zapisuje go do pliku, schowka ani konsoli.
3. Przygotuj dedykowane konto uruchomieniowe z dostępem `roles/secretmanager.secretAccessor` ograniczonym do wymaganych sekretów. [Przypnij konkretną wersję](https://docs.cloud.google.com/run/docs/configuring/services/secrets) `DEVICE_TOKEN_SHA256`. Zacznij od zerowych limitów i bez kluczy dostawców. Dopiero po nowej zgodzie na model dla osobnej rewizji przypnij `QWEN_API_KEY`, ustaw `QWEN_SCOPE=international`, dodatni `MAX_TURNS` oraz `MAX_SPEECH_CHARS=0` dla samej Justyny. Przy braku poprawnej konfiguracji podstawowej serwer nie wystartuje.
4. Dla uzgodnionego głosu zewnętrznego ustaw dodatni limit znaków, oddzielny sekret `ELEVENLABS_API_KEY` i zatwierdzone unikatowe identyfikatory `ELEVENLABS_VOICE_ADA`, `ELEVENLABS_VOICE_EWA`, `ELEVENLABS_VOICE_IGA`, `ELEVENLABS_VOICE_OLA` lub `ELEVENLABS_VOICE_ZOSIA`. Wymagane są także `ELEVENLABS_REGION` o wartości `global` albo `eu` i `ELEVENLABS_RETENTION` o wartości `standard` albo `zero`. Sprawdź uprawnienia planu i faktyczne zasady przechowywania. Nie zastępuj nieobsługiwanej konfiguracji innym regionem ani retencją.
5. Przygotuj rejestr obrazów oraz Cloud Build po zatwierdzeniu publikacji źródeł. Pracuj wyłącznie w katalogu `backend42`. [Lista wysyłki](../backend42/.gcloudignore) i [lista obrazu](../backend42/.dockerignore) dopuszczają tylko kod usługi, [Dockerfile](../backend42/Dockerfile) i plik wykluczeń. Sprawdź, że adapter ElevenLabs jest zintegrowany. W Dockerfile przypięto skrót manifestu Node 24 pobranego z rejestru Docker i zweryfikowanego lokalnie. Gcloud CLI 596.0.2 potwierdził listę pięciu plików poleceniem `gcloud meta list-files-for-upload` w katalogu backend42.

Przykład [budowy](https://docs.cloud.google.com/sdk/gcloud/reference/builds/submit) i [wdrożenia](https://docs.cloud.google.com/sdk/gcloud/reference/run/deploy) nowej, początkowo prywatnej usługi w trybie kontroli połączenia. Zmienne PowerShell oznaczają wcześniej ustalone nazwy projektu, repozytorium i konta oraz pełny adres zatwierdzonego obrazu z jego digestem. Dostosuj numer wersji sekretu do tego projektu. Wykonuj te etapy oddzielnie i przerwij po każdym błędzie.

```powershell
Set-Location backend42
$region = "europe-central2"
$imageTag = "$region-docker.pkg.dev/$project/$repository/mila:043"
gcloud builds submit . --project $project --region $region --ignore-file .gcloudignore --tag $imageTag
```

Zweryfikuj obraz, zachowaj jego digest jako część `$imageByDigest` i potwierdź, że konto uruchomieniowe ma dostęp wyłącznie do właściwych sekretów.

```powershell
gcloud run deploy mila --project $project --region $region --image $imageByDigest `
  --service-account $runtimeIdentity --invoker-iam-check --no-allow-unauthenticated `
  --cpu 1 --memory 512Mi --min 0 --max 1 --concurrency 4 --timeout 40s `
  --set-env-vars "MAX_TURNS=0,MAX_SPEECH_CHARS=0" `
  --set-secrets "DEVICE_TOKEN_SHA256=mila-device:1"
```

[Cloud Run kończy TLS](https://docs.cloud.google.com/run/docs/container-contract), a kontener nasłuchuje na `0.0.0.0:$PORT` przez HTTP/1. Nie wystawiaj samego procesu do internetu. Telefon korzysta z dokładnego adresu HTTPS usługi w domenie `run.app`. Nie wysyła tokenu IAM Google. Po akceptacji **publicznej dostępności adresu** i zabezpieczeń włącz w konsoli [dostęp publiczny przez wyłączenie kontroli Invoker IAM](https://docs.cloud.google.com/run/docs/authenticating/public). Odtąd każda trasa wymaga kodu urządzenia w aplikacji, ale sam ruch anonimowy do platformy może kosztować. Nie przyznawaj dostępu administracyjnego użytkownikom anonimowym.

Przed pierwszą płatną rozmową sprawdź odrzucenie niewłaściwego kodu, listę głosów po poprawnym kodzie, prywatność logów i wycofanie dostępu. Dopiero w zaakceptowanym zakresie sprawdź opóźnienie do pierwszego dźwięku, przerwanie podczas oczekiwania i w środku zdania, brak sieci oraz powrót do pracy po błędzie.

## Odwołanie i wycofanie

Przy zgubieniu telefonu lub podejrzeniu ujawnienia kodu najpierw przywróć wymóg Invoker IAM i sprawdź, że `allUsers` nie ma dostępu. Zatrzymaj też dostęp do dostawców w razie ryzyka kosztu. Na telefonie wybierz „Odłącz i usuń kod z telefonu”. Samo usunięcie kodu w telefonie nie unieważnia go na serwerze. Wydaj nową parę, wdróż nową wersję sekretu, skieruj cały ruch na nową rewizję i usuń publiczne ścieżki do starych rewizji, w tym tagi. Po potwierdzeniu odcięcia starych instancji wyłącz starą wersję sekretu. Stary kod ma dostać 401 po ponownym dopuszczeniu ruchu. Wycofując kod serwera, zachowaj aktualny skrót i odwołane sekrety pozostaw wyłączone. Do czasu weryfikacji korzystaj z odłączonego trybu lokalnego.
