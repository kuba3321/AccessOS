# Gemini 3.8 Flash w AccessOS

Stan na 23 grudnia 2026 r. · [adapter](gemini.mjs) · [próby techniczne](../dowody/0.3.0-ai.2-dev/README.md) · [decyzja](../docs/adr/0006-gemini.md)

Google publikuje stabilny identyfikator [`gemini-3.8-flash`](https://aistudio.google.com/docs/models/gemini-3.8-flash). Model obsługuje m.in. narzędzia i obraz. Odpowiedź jest tekstowa. Model nie udostępnia Live API ani generowania głosu. W tej próbie wybraliśmy wyłącznie tekst i cztery funkcje odczytu. W Androidzie Vosk i Justyna pozostają lokalne. Dostępu konkretnego projektu do Google nie sprawdzano.

## Najpierw porównanie bez telefonu

W katalogu projektu `node benchmark/flash-compare.mjs` sprawdza zamrożony zestaw i wypisuje plan. Brak konta, modelu, mikrofonu, ADB i opłat w tym trybie. [Pytania i kryteria](../benchmark/flash-cases.json) są jawne. Każdy dostawca dostaje te same syntetyczne pytania i kontekst. Podajemy tylko odczyty, o które poprosił, zawsze fikcyjne. Wartości oczekiwane i kryteria oceny pozostają poza modelem. Po pierwszym błędzie wykonania program przerywa przebieg.

Plik [Testuj-Gemini.cmd](../Testuj-Gemini.cmd) otwiera plan i opis zakresu. **Enter anuluje**. Uruchomienie właściwej próby wymaga jawnego potwierdzenia w konsoli i wpisania klucza Google w ukrytym polu. Tylko dla uprawnionego dewelopera po potwierdzeniu warunków projektu, zakresu i kosztu. Klucz przekazywany jest w środowisku potomnego procesu Node i w nagłówku `x-goog-api-key`. Narzędzie nie zapisuje klucza, nie zmienia systemowych zmiennych i nie umieszcza go w parametrach polecenia. Wymaga zaufanego PC. Unikaj zrzutów pamięci i wklejania klucza do czatu. Ruch testowy nie obejmuje prywatnych danych ani prawdziwego urządzenia. Łącznie najwyżej 10 zadań i 50 żądań. Liczba wywołań zależy od decyzji modelu. Po ponownym uruchomieniu limit zaczyna się od nowa.

Przed próbą sprawdź projekt i taryfę klucza w [Google AI Studio](https://aistudio.google.com/api-keys). Wymagania dla kluczy opisuje [Google](https://ai.google.dev/gemini-api/docs/api-key). Skrypt nie potrafi stwierdzić, czy Google naliczy opłatę. W przypadku dopuszczenia jedynie bezpłatnej próby sprawdź brak rozliczeń i dostępność modelu w tym projekcie. Nie przypisuj przychodzącym odpowiedziom rankingu wyłącznie na podstawie kolumn narzędzi i filtra. Znaczenie ocenia się oddzielnie. Wyjście konsolowe może obejmować surowe odpowiedzi, które zatrzymałby filtr Androida.

## Zakres danych i warunki

- [Warunki Gemini API](https://aistudio.google.com/docs/terms) określają zastosowania zawodowe lub biznesowe deweloperów i wymóg płatnych usług dla klientów API udostępnianych użytkownikom w EOG. [Polska](https://aistudio.google.com/docs/available-regions) jest obsługiwanym regionem. Techniczna dostępność bezpłatnego limitu dla dewelopera nie rozstrzyga warunków prywatnego używania przez tatę. Przed takim wdrożeniem wymagana ponowna ocena dopuszczalności i wybór odpowiedniej usługi.
- Dla osób w EOG Google stosuje zasady wykorzystania danych Paid Services również do nieodpłatnego limitu. [Monitoring nadużyć](https://aistudio.google.com/docs/usage-policies) przewiduje 55 dni retencji treści wejścia, kontekstu i odpowiedzi. Globalny endpoint nie zapewnia przetwarzania wyłącznie w UE. [Dodatkowe zasady retencji](https://aistudio.google.com/docs/zdr) obejmują m.in. buforowanie. Nie włączamy wyszukiwarki, map, plików, jawnego cache, kodu ani utrwalania rozmowy po stronie Interactions API.
- Poza powyższą próbą PC istnieje oddzielne parowanie kontrolowanego emulatora w trybie `gemini`. W takim trybie do dostawcy mogą trafić instrukcje, opisy funkcji, pytanie, do czterech wcześniejszych par, bieżące wyniki funkcji i poprzednie części odpowiedzi z tej samej tury. Odczyty AVD zawierają rzeczywiste parametry wirtualnego urządzenia. Zgoda na fikcyjny zestaw ich nie obejmuje. Program startowy sprawdza tryb QA i mikrofon przed parowaniem. Operator musi zagwarantować fikcyjne dane przez całą sesję. Brak połączenia z telefonem rodziny.

## Rozdzielenie trybów

- `Uruchom-AI.cmd` uruchamia tylko Qwena. Warianty chmurowe w [providers.mjs](providers.mjs) wymagają osobnych kluczy, dodatniego limitu `ACCESSOS_BUDGET_MICRO_USD`, ustalonego trybu i właściwego `ACCESSOS_CONFIRM`.
- Porównanie PC w [flash-compare.mjs](../benchmark/flash-compare.mjs) rozróżnia `local`, `gemini`, `openai`. Dla Google potwierdzenie ma wartość `GEMINI_FIXTURES_ONLY`, dla OpenAI `OPENAI_FIXTURES_ONLY`. Nie można mieszać tych dwóch zgód. Wariant AVD ma inne potwierdzenie z końcówką `_SYNTHETIC_ONLY` oraz oddzielne wymagania bezpieczeństwa. Zmienna nie zastępuje zgody właściciela.
- Brak ponawiania lub przełączenia dostawcy. Domyślne wywołanie planu niczego nie wysyła. Przed udzieleniem zgody na dostawcę nie należy uruchamiać danego trybu chmurowego ani szukać kluczy w systemie.

## Protokół i koszt

[REST streamGenerateContent](https://aistudio.google.com/api-reference/generate-content/stream-generate-content) w wersji v1beta. [Gemini 3.8](https://aistudio.google.com/docs/whats-new-gemini-3.8) obsługuje LOW, MEDIUM i HIGH. Wybraliśmy LOW do pierwszej próby czasu reakcji. Maksymalnie 1024 tokeny wyjściowe w kroku, 25 sekund na turę, najwyżej pięć zapytań i cztery różne odczyty. Oryginalna kolejność części, [sygnatury](https://aistudio.google.com/docs/thought-signatures.md?generate-content=true) i identyfikatory [funkcji](https://aistudio.google.com/docs/function-calling.md?generate-content=true) zostają zachowane między krokami. Sprawdzamy całą grupę przed pobraniem pierwszego wyniku, następnie czytamy kolejno i zwracamy odpowiedzi w jednej turze. Wymagamy pełnego strumienia z STOP, oczekiwanego modelu oraz [rozliczenia tokenów](https://aistudio.google.com/api-reference/generate-content). Niezgodność z rzeczywistym formatem dostawcy może zakończyć próbę błędem.

| Cena standardowa za milion tokenów w USD | Wejście | Odczyt cache | Wyjście z myśleniem |
|---|---:|---:|---:|
| Do 31 grudnia 2026 | 0,75 | 0,075 | 3,75 |
| Od 1 stycznia 2027 | 1,50 | 0,15 | 7,50 |

Źródłem stawek jest [karta Google](https://aistudio.google.com/docs/models/gemini-3.8-flash#pricing). Lokalna rezerwa zawsze używa wyższych zapowiedzianych stawek i szacuje wejście liczbą bajtów UTF-8 ciała żądania plus 2048. Rozliczenie używa czasu UTC na komputerze i sumy wejścia z dodatkowymi tokenami narzędzi. Odczyty cache zawierają się w wejściu. Myślenie dolicza się do tokenów odpowiedzi. Błąd bez pełnego rozliczenia zatrzymuje rezerwę. Jawne przekroczenie lub droższa taryfa blokuje dalsze żądania w procesie. **Lokalne 0,20 USD w skrypcie jest propozycją na jeden przebieg, nie jest gwarancją rachunku ani ustalonym budżetem AccessOS.** Brak naliczonych opłat podczas testów offline. Przed próbą online sprawdź aktualny cennik i limity projektu.
