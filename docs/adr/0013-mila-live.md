# ADR 0013 · Rozmowa Mili z dala od komputera

**Status 24.12.2026** · Przyjęte do próby 0.4.2. Wdrożenie i fizyczna rozmowa nieodebrane.

## Problem i kryteria

Tata ma wywołać Milę, usłyszeć gotowość, zadać drugie pytanie bez ponownego dotknięcia i zamknąć całą rozmowę również po utracie sieci. PC może być wyłączony. Liczą się poprawność i czas odpowiedzi po polsku, prywatność, możliwość przerwania i brak kluczy dostawców w APK.

## Opcje

- Serwer na PC z 0.4.1 wymaga dostępnego hosta i połączenia testowego. Pozostaje w osobnym środowisku testów regresji.
- Klucz dostawcy w aplikacji zwiększa ryzyko niekontrolowanego wykorzystania po wydobyciu. Nawet przy szyfrowaniu każdy klient musiałby używać go w czasie wywołania.
- Natywne audio Qwen upraszcza rozmowę, ale wymaga przekazywania dźwięku. W tym wydaniu chcemy rozpoznawać go lokalnie i niezależnie dobierać głos. Model na telefonie wymaga osobnego sprawdzenia polszczyzny, zasobów i temperatury S26.
- [Cloud Run i Secret Manager](https://docs.cloud.google.com/run/docs/configuring/services/secrets) pozwalają przenieść pośrednika i sterowanie dostępem do chmury. Funkcje Firebase, baza danych i dodatkowy system kont nie są potrzebne w pierwszej instalacji na jednym telefonie.

## Decyzja

Użytkownik uruchamia rozmowę. Telefon rozpoznaje wypowiedź po polsku przez Vosk. Po komunikacie o odbiorcach oraz świadomym uruchomieniu profilu wysyła tekst przez HTTPS do własnego serwera. Dostęp wymaga osobnego losowego kodu urządzenia chronionego przez [Android Keystore](https://developer.android.com/privacy-and-security/keystore). Serwer posiada wyłącznie skrót kodu i sekrety dostawców. Rozpoznane wartości lokalne nie trafiają do historii modelu.

```text
Mikrofon → Vosk PL → koordynator sesji Androida
  ├─ STOP, zmiana głosu i odczyty bez internetu → telefon
  └─ pytanie online → HTTPS → Cloud Run → Qwen → sprawdzenie decyzji
       → Android → odczyt systemowy lub odpowiedź zdaniami
       → lokalna Justyna / opcjonalnie Cloud Run → ElevenLabs → AudioTrack
Ukończenie odtworzenia → do 6 par w RAM → kolejne pytanie
Przerwanie → anulowanie bieżącej pracy i dźwięku
STOP / utrata okna → usunięcie sesji i zamknięcie mikrofonu
```

[Qwen3.8 Flash](https://docs.qwencloud.com/models/qwen3-8-flash) bez rozszerzonego rozumowania jest kandydatem ze ścisłym schematem odpowiedzi. Wyniki [dziesięciu zapytań](../../dowody/0.4.2/README.md) nie dowodzą przewagi nad innymi modelami. Osobny adapter głosowy wspiera [strumieniową syntezę](https://elevenlabs.io/docs/api-reference/text-to-speech/stream) po zgodzie na wysłanie treści odpowiedzi, w tym odczytów telefonu. Domyślna Justyna działa bez takiej zgody.

## Ryzyka i warunki powrotu do decyzji

Ograniczenia polskiego ASR, sprzętowego tłumienia echa, opóźnienie pierwszego żądania, omylność kontroli tekstu, odtwarzanie początku wypowiedzi przed awarią, utrata kodu, możliwe koszty ruchu publicznego. Budżety w pamięci tracą stan po restarcie. Jeden profil urządzenia. Bez automatycznych ponowień, uruchamiania innych aplikacji, kont, banku i wysyłki. Użytkownik może zatrzymać rozmowę, usunąć profil i skorzystać z odczytów lokalnych.

Do ponownego wyboru przy problemach z echem na Samsungu, błędach w odczytach, nieakceptowalnym opóźnieniu, potrzebie wielu urządzeń, zmianie retencji lub wprowadzeniu limitu miesięcznego. Procedura odcięcia, rotacji i ograniczenia ruchu w [opisie serwera](../Backend042.md). Poprzedni stan źródeł to lokalne `refs/accessos/base042`. Nie zastępuj nieznanych ustawień telefonu przy wycofaniu.
