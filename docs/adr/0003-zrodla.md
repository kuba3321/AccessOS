# ADR 0003 • Kontekst telefonu i zakres danych

23.12.2026 · ograniczenie prób przed dostępem do rzeczywistych danych

**Problem.** Tekst ekranu bywa niepełny, z innego konta lub zawiera instrukcję dla asystenta. Zmiana okna w 0.2.0 kończy zadanie.

**Kryteria.** Niezależny STOP, odwołalna zgoda, pochodzenie i aktualność danych, minimalny zakres, dostępne potwierdzenie, samodzielny powrót po błędzie.

**Dowody.** [Android i Samsung](../research/android.md), [zagrożenia i kontrola skutku](../bezpieczenstwo.md), [obecny cykl życia](../../app/src/main/java/pl/accessos/MainActivity.kt).

**Opcje i wybór.** W 0.3.0 wyłącznie własny ekran, fikcyjne źródła, wyniki do odczytu i symulacja zmiany okna. W dalszej kolejności świadomie udostępniony fragment, integracja o adekwatnym zakresie, drzewo, obraz/OCR jeśli odrębnie dopuszczony i potrzebny. Sprawdzić zgodność źródeł. Przed kolejnym krokiem ponownie pobrać stan. Tylko lokalny wykonawca może zaakceptować propozycję. Przy efekcie o nieznanym stanie najpierw sprawdzić, bez automatycznego powtórzenia.

**Odrzucone teraz.** Stałe zdjęcia ekranu nie gwarantują aktualności, zwiększają koszt i ekspozycję. Samo drzewo może nie zawierać pomiaru lub elementu poza ekranem. Pełny dostęp do poczty jest nieproporcjonalny do próby odczytu fikcyjnego listu. Żadnej trwałej historii rozmów, niejawnego uczenia preferencji ani stałego sekretu dostawcy w APK.

**Ryzyko i powrót do decyzji.** Nawet wyspecjalizowana integracja może mieć zbyt szerokie uprawnienia. Rozważyć na nowo po dowodzie działania niezależnego przerwania i prywatnej trasy na Samsungu, osobnym uzgodnieniu źródła i weryfikacji warunków dostawcy. Bank, płatności, kody i okna chronione pozostają poza wykonawcą.
