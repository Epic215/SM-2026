# SM-2026
## Aplikacja do śledzenia nawyków (HabitTracker)
Aplikacja ma za zadanie pomagać użytkownikowi w budowaniu pozytywnych nawyków i ograniczaniu tych negatywnych. Ma umożliwiać codzienne zaznaczanie wykonanych nawyków, a następnie analizować ich liczbę oraz prezentować podsumowanie dnia i statystyki w dłuższym okresie.
Dodatkowo użytkownik będzie mógł wybrać bardziej wyspecjalizowane, wbudowane nawyki, np. związane ze stopniową poprawą godziny wstawania albo z ograniczaniem zbyt długiego korzystania z wybranych stron i aplikacji.

# Roadmap

| Priorytet | Funkcja                                                                                                                | Status |
|-----------|------------------------------------------------------------------------------------------------------------------------|--------|
| **Must** | Zarządzanie nawykami (dodawanie, edycja, usuwanie)                                                                     | ✅ |
| **Must** | Podstawowe ustawienia nawyku: nazwa, typ (pozytywny lub negatywny) i częstotliwość (np. codziennie, 3 razy w tygodniu) | ✅ |
| **Must** | Codzienne oznaczanie wykonania nawyku                                                                                  | ✅ |
| **Must** | Kalendarz z historią wykonanych nawyków                                                                                | ✅ |
| **Must** | Podsumowanie dnia                                                                                                      | ✅ |
| **Must** | Statystyki tygodniowe i miesięczne: liczba wykonań, skuteczność w procentach, aktualna i najdłuższa seria              | ✅ |
| **Must** | Wbudowany nawyk: stopniowa poprawa godziny wstawania                                                                   | ✅ |
| **Must** | Wbudowany nawyk: ograniczenie czasu na wybranych stronach i w aplikacjach                                              | ✅ |
| **Should** | Ukrywanie zakończonych nawyków z zachowaniem ich historii i statystyk                                                  | ✅ |
| **Should** | Dedykowane statystyki dla każdego wbudowanego nawyku, dopasowane do sposobu jego mierzenia                             | ✅ |
| **Should** | Rozszerzona biblioteka wbudowanych nawyków                                                                             | ✅ |
| **Should** | Wykonanie czytelnej instrukcji dla użytkownika                                                                         | |
| **Should** | Nawyki mierzalne (np. liczba szklanek wody, minuty)                                                                    | ✅ |
| **Should** | Przypomnienia                                                                                                          | ✅ |
| **Could** | Notatki do wybranych dni                                                                                               | |
| **Could** | Widget na ekran główny                                                                                                 | |
| **Could** | Import danych                                                                                                          | |

- **Must**: podstawowe działanie aplikacji. Bez tych funkcji aplikacja nie spełnia swojego zadania.
- **Should**: dodatki, które poprawiają wygodę użytkowania, ale aplikacja działa także bez nich.
- **Could**: opcjonalne rzeczy, które mogą się pojawić, ale nie muszą.

## Technologie
- Kotlin + Jetpack Compose
- Android Studio

## Grupa
- Maciej Michoń

## Postępy prac

- **12–15.10.2026**: ustalenie zakresu aplikacji i przygotowanie roadmapy funkcji (Must / Should / Could)
- **17.10.2026**: przygotowanie środowiska: utworzenie projektu w Android Studio (Kotlin + Jetpack Compose), konfiguracja Gradle
- **31.10.2026**: warstwa danych (Room: nawyki i wpisy dni) oraz nawigacja z dolnym paskiem
- **01.11.2026**: dodawanie, edycja i usuwanie nawyków, lista z odhaczaniem ostatnich dni, nawyki sporadyczne, podsumowanie dnia
- **06.11.2026**: statystyki (wykonania, skuteczność, aktualna i najdłuższa seria) z testami jednostkowymi, ekran szczegółów nawyku z kalendarzem historii
- **08.11.2026**: nawyki negatywne (potknięcia, dni bez potknięcia), kalendarz wszystkich nawyków, ekran statystyk z heatmapą i rankingiem
- **14.11.2026**: wbudowany nawyk „wcześniejsze wstawanie”: katalog wbudowanych, ustawienia (cel, krok, tolerancja, czas na zaznaczenie), wpisywanie godziny, automatyczna porażka po deadline
- **15.11.2026**: wbudowany nawyk „limit czasu w aplikacjach”: wybór appek, dzienny limit, odczyt UsageStatsManager, uprawnienie dostępu do danych o użyciu
- **12.12.2026**: migracja bazy danych (v3) pod funkcje Should (zakończone, mierzalne i przypominane nawyki, tabela sesji skupienia)
- **13.12.2026**: wbudowany nawyk „blok skupienia”: sesje Pomodoro o stałej porze z przerwami, dniami tygodnia, wibracją i przerywaniem po wyjściu z aplikacji
- **14.12.2026**: nawyki mierzalne (pozytywne i negatywne): ilościowe z dowolnym dodawaniem wartości oraz czasowe ze stoperem dokładnym co do sekundy
- **15.12.2026**: dedykowane statystyki i wykresy (wbudowane i mierzalne), uzupełnianie historii czasu w aplikacjach, ukrywanie zakończonych nawyków z zachowaniem statystyk oraz przypomnienia (AlarmManager)
