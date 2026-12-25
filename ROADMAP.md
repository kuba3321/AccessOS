# AccessOS · mapa rozwoju

Mila ma umożliwić osobie niewidomej samodzielną obsługę Androida za pomocą mowy po polsku. Kod 0.7.0 jest gotowy do dalszego rozwoju. Odbiór użytkowy pozostaje otwarty. Projekt nie jest jeszcze przeznaczony do codziennego użytku.

| Etap | Zakres | Stan |
| --- | --- | --- |
| 0.6.x | Sterowanie Androidem, obserwacja, obraz i lokalne zabezpieczenia | [Infrastruktura](dowody/0.6.3/README.md) z otwartym odbiorem |
| 0.7.0 | Wymienne modele, rejestr narzędzi, kontekst sesji i łączone odczyty | [Lokalny pilot](dowody/0.7.0/README.md), bez nowego wdrożenia |
| 0.7.1 | Zależne narzędzia, korekty planu i doprecyzowanie celu w obrębie zadania | Propozycja do zatwierdzenia, bez implementacji |
| 0.8.x | Pamięć i uczenie aplikacji | Plan |
| 0.9.x | Secure Identity | Plan |
| 0.10.x | Integracje i komunikacja | Plan |
| 0.11.x | Połączony ekosystem urządzeń | Plan |
| 0.12.x | Głos i dostępność | Plan |
| 0.13.x | Optymalizacja inteligencji | Plan |
| 0.14.x | Weryfikacja rzeczywistego użytkowania | Plan |
| 1.0 | Mila Daily | Po odbiorze na docelowym urządzeniu |

## Granice wydania 0.7.0

- [Decyzja architektoniczna](docs/adr/0024-intelligence-070.md) i [zgodność serwera z aplikacją](docs/Uruchomienie070.md) określają obecny kontrakt. Advanced pozostaje wyłączony. Zwykła aktualizacja kodu nie wdraża backendu.
- Wcześniejsze plany i raporty są historyczne. Ich odwołania do lokalnych rewizji, multimediów, pomiarów, APK i prywatnych środowisk mogą być dostępne wyłącznie w pierwotnym katalogu projektu.
- Prywatne repozytorium GitHub przechowuje historię źródeł i dokumentacji z usuniętymi danymi prywatnymi. Po anonimizacji identyfikatory commitów różnią się od lokalnych. W dwóch historycznych skryptach operatora adres środowiska zastępuje symboliczny adres w domenie .invalid. Nie używać go do parowania.
- Zgoda na synchronizację 0.7.0 dotyczy tylko prywatnego repozytorium. Nie obejmuje udostępniania sekretów, prywatnych materiałów, wydania publicznego, kolejnego pushu ani wdrożenia.
