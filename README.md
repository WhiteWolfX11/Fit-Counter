# Fit Counter

Mobilna aplikacja (Android) do liczenia kalorii i składników odżywczych, oparta na **rozpoczętych paczkach** produktów i **lokalnych modelach AI**.

## Jak zainstalować na telefonie

1. Na telefonie otwórz stronę **Releases** tego repozytorium:
   - `latest` – wersja z gałęzi `main`,
   - `preview` – najnowsza wersja testowa (z otwartego PR).
2. Pobierz `FitCounter.apk` i otwórz plik. Android poprosi o zgodę na instalację z tego źródła – zezwól.
3. Kolejne wersje instalują się jako aktualizacja (dane zostają), bo APK jest zawsze podpisany tym samym kluczem testowym.

Wymagany Android 8.0+ z Usługami Google Play (skaner kodów i model usuwania tła są dostarczane przez Google Play).

## Co potrafi

- **Ekran główny**: ile kcal zostało, paski białka/tłuszczu/węglowodanów/błonnika (ile dobić) oraz limity cukru i soli, rozpoczęte paczki, wykres 7 dni, bilans tygodnia, seria dni.
- **Rozpoczęte paczki**: suwak pokazujący zużycie w **gramach i %**, „Zjadłem porcję” (g lub %), „Poczęstowałem” (odlicza, nie liczy do Twoich kalorii), ręczna korekta z ostrzeżeniem, gdy ustawiasz mniej niż wcześniej, „Zakończ paczkę” – dolicza brakującą resztę (korekta niedoszacowań) albo oznacza ją jako oddaną/wyrzuconą.
- **Szybkie dodawanie z wagi**: wyszukaj po nazwie albo zeskanuj kod, wpisz gramy. Jeśli paczka jest otwarta – ilość trafia do niej. Gdy przekracza zawartość paczki, aplikacja pyta: zamknąć paczkę / przejść do nowej / poprawić.
- **Nowy produkt z AI**: kod kreskowy → zdjęcie tyłu opakowania (OCR odczytuje tabelę wartości odżywczych, wszystko można poprawić) → zdjęcie paczki (wycięcie z tła + lekkie upiększenie). Nazwa jest podpowiadana z największego napisu na froncie.
- **Posiłki**: zapisany zestaw produktów w kolejności ważenia; „Jem ten posiłek” podsuwa produkty krok po kroku z domyślnymi gramami, można pominąć lub zamienić produkt i zapisać zmiany.
- **Co zjeść?**: dobiera 1–3 produkty i ich gramaturę, żeby jak najlepiej domknąć pozostałe kcal i makro (preferuje otwarte paczki).
- **Statystyki**: 7 i 30 dni, średnie (7/30/całość), bilans i szacowana zmiana masy, dni w celu / ponad cel, rozkład makro, główne źródła kalorii, poczęstunki, rekord, pełna historia z edycją wpisów.
- **Cele**: ręcznie albo z kalkulatora (Mifflin-St Jeor + aktywność + redukcja/utrzymanie/masa).

## Modele AI (lokalnie, oszczędnie)

| Zadanie | Model | Rozmiar / działanie |
|---|---|---|
| Kod kreskowy | Google ML Kit Code Scanner | przez Usługi Google Play, offline |
| Odczyt etykiety | ML Kit Text Recognition (Latin) + parser tabeli PL/EN/DE | ~4 MB w APK, offline |
| Usunięcie tła | ML Kit Subject Segmentation | mały model z Google Play, offline |
| „Upiększenie” zdjęcia | klasyczne filtry (kadr, kontrast, nasycenie, cień) | bez modelu generatywnego – produkt wygląda tak samo |

Modele uruchamiają się tylko w momencie zrobienia zdjęcia, nic nie działa w tle.

## Budowa

`./gradlew assembleRelease` – APK w `app/build/outputs/apk/release/`. GitHub Actions buduje APK przy każdym pushu, uruchamia testy, test na emulatorze (zrzuty ekranu w artefakcie `screenshots`) i publikuje APK w Releases.

Stos: Kotlin, Jetpack Compose (Material 3, ciemny motyw), Room, Navigation Compose, Coil, ML Kit.
