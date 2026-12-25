# 0.7.0 · Intelligence & Architecture

Baza lokalna `refs/accessos/base070` odpowiada 0.6.3. Zachować umowy /v1 i /v2, budżety, lokalny STOP i granicę Secure Identity. Bez wdrożenia i prób u dostawców.

1. W osobnych drzewach rozwinąć providers.mjs i qwen.mjs (adaptery), capabilities.mjs (rejestr i strategia), MilaSession.kt (selekcja kontekstu w RAM). Każdy autor sprawdza własny kontrakt na danych syntetycznych.
2. Połączyć w plan.mjs, server.mjs i runtime70.mjs. Sprawdzać zgodność możliwości z przygotowanym żądaniem i stan postępu. Jedna dodatkowa decyzja przed wydaniem akcji wyłącznie po rezerwacji w ledger.mjs. Żadnego automatycznego powtórzenia działania ani zmiany planu cenowego.
3. Po stronie Androida rozszerzyć MilaClient, Control60 i MilaConversation. Nagłówek X-Mila-Agent negocjuje wersję 70 bez zmiany formatu JSON. Wspólne odczyty bez operacji zapisu, ponowna kontrola uprawnień, lokalna mowa i anulowanie. Zachować Scope61 i jego dowody po pauzie.
4. Recenzja krzyżowa, kompilacja, lokalne próby połączenia, ochrony danych i limitów. Warunkiem odbioru infrastruktury jest odrzucenie obcych narzędzi, niedozwolonego odczytu, powtórzonej decyzji i spóźnionej zgody. Zachować stary APK i udokumentować ograniczenia sprzętowe.
