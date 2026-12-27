# Wdrożenie 0.8.1 · Warszawa

Za zgodą właściciela zaktualizowano usługę mila, example-project, europe-central2. [Pakiet](Backend081.md) z punktu 15c5397, lista 18 plików sprawdzona z archiwum i źródłami. Cloud Build build-example, ten sam wykonawca mila-build i repozytorium obrazów. Obraz sha256:43704618d84426300e83c8ec5e351d02c36c0c4b532738915535434f5771c0d1. Nowa rewizja revision-example dostała najpierw adres kontrolny bez udziału w ruchu. Po sprawdzeniu przejęła 100% ruchu. Usunięto adres kontrolny. Poprzednia mila-00016-m4s pozostała dostępna.

## Odbiór i ograniczenia

- Porównano gotowość, obrazy, zmienne, odwołania do wersji sekretów, uprawnienie wywołania usługi, ruch, zasoby, porty, kontrolę startu, konto mila-runtime, skalowanie do jednej instancji, współbieżność 4 i czas 200 s. Bez zmiany kont, sekretów, modelu qwen3.8-flash, odbiorcy qwen-sg i bez Advanced.
- Przed i po przełączeniu odmowa 401 dla katalogu głosów i tury bez autoryzacji oraz 412 dla niezgodnego odbiorcy przy parowaniu. Bez użycia kodu właściciela. Testy izolowane lokalne obejmowały dawne profile, brak uzgodnienia, przywiązanie 81 do poświadczenia i separację deweloperską. Nie podmieniano rzeczywistego telefonu. Brak odbioru pełnej rozmowy, rzeczywistego parowania i prób AI.
- Licznik przed i po identyczny. Brak aktywnego zadania, 237/300 wywołań dziennie i 357/6000 miesięcznie, odpowiednio 807/30000 i 1755/300000 znaków, 1380/7200 i 1380/72000 sekund. Miesiąc w liczniku 2026-12. Bez naruszenia historycznych rezerwacji i trzech braków rozliczenia. Koszt modelu wg licznika 0,3722931 USD i rezerwacja 0,00510038 USD, limit 0,60 USD. Głos 1755 × 40000 + 1380 × 61112 nanoUSD, limit 0,4600032 USD. Bez nowych obciążeń AI i głosu. Koszt usług Google zależy od wykorzystania konta.
- W razie problemu wstrzymać nowe sesje. Wykonać wskazane poniżej przełączenie, potwierdzić ruch, gotowość i odmowę bez autoryzacji. Nie resetować licznika. Rozszerzenia 70/71/81 będą niedostępne po powrocie. Nie wykonywano próbnego wycofania. [Procedura Cloud Run](https://cloud.google.com/run/docs/rollouts-rollbacks-traffic-migration).

```powershell
gcloud.cmd run services update-traffic mila --project=example-project --region=europe-central2 --to-revisions=mila-00016-m4s=100
```
