# AccessOS 0.9.x · Secure Identity

Cel użytkowy to odłączenie dostępu, prywatny krok w systemie i świadomy powrót bez ponowienia operacji. Jeden właściciel. Bazą jest lokalny punkt 6a5120f. Utrzymujemy jedną aplikację w Kotlinie, jeden stan zadania, dotychczasowe mechanizmy ARTEMIS i jeden serwer Node. Warunki odbioru urządzenia są odrębne od integracji.

| Kolejność | Zakres i zależności | Warunek techniczny |
|---|---|---|
| 0.9.0 | Identity90, MilaVault, DailyAccess, ledger, server, asr | Zmiana parowania odcina starą generację. Odwołanie nie obejmuje nowej sesji. Zachowane rozliczenie |
| 0.9.1 | Privacy91, Handoff91, Handoff91Navigation, MilaCloudEar, Voice61, DailyActivity | Bez potwierdzenia zamknięcia nagrywarek brak wejścia do autoryzacji. Po powrocie tylko świeże sprawdzenie |
| Decyzja | Oddzielna poprawka dla 0.8.1 | Bez rozszerzeń 82 i 93. Zgoda właściciela przed wdrożeniem |
| 0.9.2 | Workspace92, DailyActivity, IntegrationHub50, Mail48Http | Jedna próba OAuth w RAM, tylko odczyt. Brak kontynuacji starego dostępu po terminie |
| 0.9.3 | Policy93, NativeApproval93, Memory80, Selection93, MilaClient, MilaSession i serwer | R3 wymaga potwierdzenia systemu dla jednej operacji. 93 wymaga odrębnego parowania i zgody. Zero treści wpisu w żądaniu |
| 0.9.4 | MemoryPages94, MemoryRows94, MemoryActivity80, Experience82, PublicLearning94, Explore83, Control60 | Sprawdzona publikacja nowego magazynu, świeży widok i zgoda dla publicznej wizyty. Żadnego zapisu treści ekranu |

Podział pracy obejmował serwer i protokół, głos i powrót z okna oraz migrację i rozpoznawanie interfejsów. Lead integrował aplikację, politykę, konta, pamięć, poprawkę serwera i pakiet. Po recenzji uzupełniono kopiowanie profilu, treść zgody, kontrolę spóźnionych odpowiedzi, powiadomienie o utracie sesji i termin weryfikacji konta.

[Decyzja i ryzyka](../../adr/0028-identity-09.md) · [Wydanie lokalne i dowody](../../../dowody/0.9.4/README.md)
