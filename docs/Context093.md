# Jednorazowy wybór kontekstu 0.9.3

Kod [serwera](../backend42/server.mjs) wdrożono w [0.9.6](Deploy096.md). [Wcześniejsza 0.8.1](Deploy081.md) nie obsługiwała tego trybu. Serwer przyjmuje wyłącznie bieżące pytanie, ściśle ograniczony opis wyboru i techniczne pola zadania. Nigdy nie dołącza wpisu, jego lokalnego identyfikatora, nazwy, aliasów ani wyniku wyszukania. Sam tekst pytania użytkownika może zawierać dane prywatne. Filtr wykrywa tylko część takich treści. Nie należy dyktować sekretów ani zakładać, że pytanie zostanie zanonimizowane.

## Parowanie i użycie

1. Przy `POST /v1/pair` klient zgłasza `X-Mila-Agent: 70`, `X-Mila-Memory-Client: 81`, `X-Mila-Identity-Client: 90` oraz `X-Mila-Context-Client: 93`. Serwer potwierdza 81, [90](Session090.md) i `X-Mila-Context: 93`. [Rejestr](../backend42/ledger.mjs) wiąże `phone93` z bieżącym poświadczeniem albo umieszcza `context93` w jednorazowo utworzonym profilu próbnym. Starszy profil ani klucz właściciela nie dają tego uprawnienia. Negocjacja 82 pozostaje niezależna.
2. Telefon musi uzyskać osobną zgodę dla jednego zadania, określić odbiorcę, przedstawić użytkownikowi zakres wysyłki i zachować lokalny STOP. Potwierdzenie serwera oznacza techniczną obsługę protokołu. Nie dowodzi zgody człowieka.
3. Na odpowiedniej dla odbiorcy trasie `POST /v2/turn` lub `POST /v2/agent` klient stosuje nagłówki 70, 71 i 81 oraz parę `X-Mila-Context: 93` i `X-Mila-Selection`. W JSON wymagane są jednocześnie `"memory81":"single"` i `"context93":"selected"`. Znacznik w treści chroni przed potraktowaniem polecenia przez starszy serwer jak zwykłego pytania 81. Tylko nowe zadanie o sekwencji zero, pusta lista narzędzi i historii oraz wyłącznie głos lokalny. Bez ekranu, kontynuacji, zadań dziennych, 82 i Advanced.
4. Telefon wymaga potwierdzenia `X-Mila-Context: 93` obok wcześniejszych potwierdzeń oraz kompletnego strumienia zakończonego przez `done`. Błąd, niezgodna wersja, blokada, cofnięcie zgody, zmiana profilu, rewizji wpisu lub STOP unieważniają lokalny wybór. Nie ponawiać samoczynnie i nie wracać do trybu 81 w ramach tej prośby.

## Dopuszczone wartości i wynik

| Wartość X-Mila-Selection | Zakres odpowiedzi |
| --- | --- |
| `person`, `place`, `device`, `fact` | [Model](../backend42/memory81.mjs) zna jedynie rodzaj wpisu i pytanie. Dostępne są `recall_selected` z pustym obiektem i `refuse`. Serwer sam wstawia typ z bieżącego żądania, np. `{"type":"memory","value":"selected\|person\|\|"}`. Telefon sprawdza aktualny wybór i zgodność typu, ponownie odczytuje dokładnie ten wpis i czyta wynik lokalnie. Brak uprawnienia do ogólnego wyszukania, modyfikacji i generowania treści wpisu. |
| `slow`, `normal`, `fast` | Preferencja wpływa na polecenie dotyczące stylu ogólnej odpowiedzi. Jedynym narzędziem jest odmowa. Zwykła odpowiedź `say` przechodzi pełną [walidację mowy](../backend42/plan.mjs) i filtr 81 dla każdego fragmentu. Maksymalnie cztery fragmenty po 450 znaków i 900 łącznie. Serwer nie zmienia szybkości lektora. |

Przy pomieszaniu trybów lub błędzie formatu serwer odmawia przed wysyłką. Brak uprawnienia przy próbie rezerwacji może dać 429. Niedostępne narzędzie lub błędne argumenty modelu kończą obsługę bez przekazania działania. Nie wolno uznawać odmowy za potwierdzenie odczytu. Do rejestru nie trafia wybrany typ ani tempo. Po zakończeniu zadanie nie daje prawa do kontynuacji. Kolejna prośba ma własny zakres i budżet.

[Testy lokalne](../backend42/context93.test.mjs) korzystają z pętli zwrotnej, atrap transportu oraz pamięciowego rejestru. Sprawdzają obie trasy, ponowne parowanie i powrót starszego kodu, weryfikację narzędzi, odmowy, brak wyboru w logach i oddzielenie zwykłych próśb 81. Nie obejmują rzeczywistej usługi, trafności odpowiedzi modelu, odsłuchu ani dostępności na telefonie.
