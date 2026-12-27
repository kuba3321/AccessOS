# AccessOS 0.7.1 · plan implementacji

Punkt wyjścia `refs/accessos/base071` wskazuje na stan 0.7.0 z mapą rozwoju. Celem jest odczyt, obliczenie i weryfikacja w jednej sesji. Właścicielem wykonania pozostaje telefon. Zmiany lokalne, bez wdrożenia i prób użytkowych.

1. W `backend42/runtime70.test.mjs` i testach Kotlin odtworzyć brak zależnych odczytów, wygaśnięcie odpowiedzi i ryzyko zmiany zakresu przy kontynuacji. Ograniczyć próby do kontraktów i zabezpieczeń.
2. Trzy osobne drzewa. Agent grafu rozszerza warstwę obliczeń o `Flow71.kt`, zamraża wykonane węzły i kontroluje zmianę znaczenia wyników. Agent rozliczeń rozszerza `ledger.mjs` i `runtime70.mjs` o licznik Advanced, sekwencję i dowód kontynuacji. Agent kontekstu rozszerza `MilaContext70.kt` i `MilaSession.kt` o związki wybranych tur oraz pytanie ważne po odsłuchu.
3. Lead łączy `MilaClient`, `MilaConversation` i `Task50` z serwerem przez opcjonalne rozszerzenie 71. Serwer wiąże kolejny krok z pierwotnym celem, zgodami i poprzednim wynikiem. Nie wysyłać pomiarów. Zmiana strategii po błędzie wyłącznie w zakresie pierwszego celu. Oddzielić dowody narzędzi od niezaufanej wiedzy. Rozszerzenie dopiero po nowej informacji i zgodzie.
4. Recenzja krzyżowa, zintegrowane sprawdzenie kontraktów na syntetycznych odpowiedziach oraz kompilacja. Odrzucić zmieniony dowód, niezaoferowany krok, pętlę, ponowienie zatwierdzonego odczytu, przeterminowany wynik i zgodę wynikającą z dopytania. Przygotować lokalny pilot oraz pakiet serwera, zachować 0.7.0.
