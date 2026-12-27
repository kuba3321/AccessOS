# Cel zadania podczas prywatnego kroku

Po powrocie użytkownik może usłyszeć swoje polecenie razem z doprecyzowaniem i poprawkami. Odsłuch powinien odbyć się na telefonie po wybraniu przypomnienia. Jeśli brakuje części prośby, Mila ma o tym powiedzieć i poprosić o ponowne podanie całego celu po zakończeniu prywatnego kroku. W trakcie logowania mikrofon Mili pozostaje wyłączony. STOP kończy oczekiwanie.

## Co zachowuje telefon

[Capsule96](../app/src/main/java/pl/accessos/Capsule96.kt) obsługuje od jednej do sześciu wypowiedzi użytkownika w ramach jednego zadania. Każda ma do 500 jednostek UTF-16. Treść może mieć łącznie 3000 jednostek. Przypomnienie łączy wypowiedzi w kolejności, z jednym znakiem nowej linii pomiędzy nimi. Przy sześciu pełnych wypowiedziach całość z separatorami ma 3005 jednostek. Przekroczenie limitu liczby wypowiedzi oznacza odmowę. Dłuższy pojedynczy wpis jest pomijany w całości i blokuje kontynuację. Moduł nie skraca tekstu.

- Pole `missing` oznacza niepełny cel. Ustawia je brakująca wartość zgłoszona przez prowadzącego zadanie lub odrzucona wypowiedź. W takim stanie nie ma celów gotowych do wykonania. Należy odtworzyć `clarification`, nawet gdy pozostały bezpieczne fragmenty do lokalnego przypomnienia. Gdy połączenie kilku fragmentów ujawnia podejrzenie sekretu, moduł odrzuca ich całość.
- Dla planu do sześciu podcelów każda zależność musi wskazywać wcześniejszy podcel. Statusy pochodzą z lokalnej weryfikacji. Wykonane i niepewne punkty wypadają z kolejki. Punkt oczekujący na niepewny wynik pozostaje zablokowany. Niezależny odczyt może być gotowy. Zasada nawiązuje do [Planner61](../app/src/main/java/pl/accessos/Planner61.kt) i [Resume63](../app/src/main/java/pl/accessos/Resume63.kt).
- `remaining` zawiera niepodjęte punkty, `ready` tylko punkty z potwierdzonymi zależnościami. Bez planu `goals` zwraca chronologiczne wypowiedzi stanowiące jedną prośbę. Z planem zwraca treść gotowych podcelów. Jeśli kolejny odczyt wymaga brakującej wartości, prowadzący zadanie musi zgłosić `needsClarification`. Sam status poprzedniego punktu nie dostarcza tej wartości.

Pamięć działa tylko w RAM. Moduł nie przechowuje ekranów, wyników, zgód, zleconych czynności ani nagrań. Kod prowadzący zadanie kontroluje czas, zgodę na każde użycie, bieżące parowanie, aplikację, STOP i świeży widok. Przy zakończeniu wywołuje `forget()` i zwalnia własne kopie. JVM nie gwarantuje natychmiastowego fizycznego wymazania napisów. Moduł nie uruchamia mikrofonu, transportu ani operacji na koncie.

## Daty i liczby

[Values96](../app/src/main/java/pl/accessos/Values96.kt) oddzielnie sprawdza pytanie oraz etykietę wyniku do 512 jednostek UTF-16. Akceptuje między innymi godziny, daty kalendarzowe, ceny z jednostką, temperaturę, odległość i procenty. Odrzuca podejrzenie danych logowania, dane kontaktowe, część identyfikatorów oraz niejednoznaczne ciągi co najmniej czterech cyfr, także rozdzielone odstępami lub interpunkcją. Odmowa może dotyczyć zwykłej liczby bez jednostki. Filtr formatu nie rozpozna każdego sekretu. Nie podawaj haseł ani kodów, także słownie.

Sprawdzanie służy wyłącznie do kwalifikacji danych. Nie wybiera narzędzia i nie nadaje uprawnień. Dopuszczenie pytania lub etykiety do użycia na telefonie nie zezwala na wysłanie treści. Filtr tekstu nie chroni nagrania przesłanego wcześniej przy zdalnym rozpoznawaniu mowy. Zmiana nie rozszerza reguł pamięci osobistej.

## Sprawdzenie i wycofanie

[Testy punktu przerwania](../app/src/test/java/pl/accessos/Capsule96Test.kt) sprawdzają brak danych, korekty, granice długości, zależności i odrzucanie podzielonego sekretu. [Testy formatów](../app/src/test/java/pl/accessos/Values96Test.kt) obejmują fikcyjne etykiety, daty, kwoty i kody. To testy JVM. Odsłuch, przerwanie, kolejność fokusu i zachowanie na urządzeniu wymagają osobnego odbioru.

Aby wycofać rozszerzenie, należy zakończyć bieżące oczekiwanie, zwolnić zawartość RAM i odłączyć obsługę rozszerzonego celu. Powrót do [pilota 0.9.5](Help095.md) wymaga osobnego, zgodnego profilu. Klient 96 nie przełącza trwającej próby na wcześniejszy protokół. Nie przenosi się zgody ani danych z poprzedniej próby.
