# Yeti Player — Android TV

Nowoczesny odtwarzacz lokalnych plików MP3 i MP4, przygotowany z myślą o Android TV oraz projektorach z pilotem.

## Funkcje

- Biblioteka lokalnych plików MP3 i MP4 oparta na Android MediaStore.
- Odtwarzanie przez AndroidX Media3 / ExoPlayer.
- MP4 startuje domyślnie w trybie audio-only: ścieżka obrazu jest wyłączona w selektorze odtwarzacza, a dźwięk pozostaje aktywny.
- W odtwarzaczu MP4 znajduje się przycisk włączania obrazu.
- Duże kafelki 16:9 z zaokrąglonymi rogami, obsługa fokusu i pilota.
- MP3: najpierw używana jest okładka osadzona w pliku; gdy jej nie ma, aplikacja próbuje znaleźć pasującą okładkę albumu w publicznym API Deezer.
- MP4: aplikacja wyciąga klatkę z połowy lokalnego pliku i zapisuje ją w pamięci podręcznej.
- Dla MP3 bez okładki i bez wyniku z Deezer aplikacja sprawdza, czy biblioteka zawiera lokalny MP4 o podobnym tytule; wtedy używa jego środkowej klatki.
- Miniatury trafiają do cache, więc nie są dekodowane ani pobierane przy każdym odświeżeniu ekranu.
- Bez reklam, bez konta, bez logowania.

### Ważne ograniczenie dotyczące okładek

W tej wersji nie ma automatycznego przeszukiwania YouTube ani pobierania klatek z przypadkowych filmów internetowych. Takie rozwiązanie wymagałoby zewnętrznego, stabilnego API wyszukiwania filmów i obsługi jego warunków/licencji; nie chcę opierać aplikacji na kruchym scrapowaniu stron. Zamiast tego Yeti Player korzysta z okładek albumów Deezer, metadanych MP3 i klatek z lokalnych plików MP4. Jeśli nie ma żadnego pasującego źródła, zostaje estetyczne tło zastępcze.

## Wymagania projektu

- Android Studio z obsługą Android Gradle Plugin 8.13.
- JDK 17.
- Android SDK Platform 36.
- Gradle 8.13.
- Minimalny Android: API 23.
- Target SDK: 32, aby zachować klasyczne uprawnienie `READ_EXTERNAL_STORAGE` na projektorach z Androidem 11–13/API 30–32.

## Budowanie APK przez GitHub Actions

W repozytorium jest gotowy workflow: `.github/workflows/build-apk.yml`.

1. Rozpakuj ZIP na komputerze.
2. Utwórz nowe repozytorium na GitHubie, np. `yeti-player`.
3. Prześlij **zawartość** rozpakowanego folderu do głównego katalogu repozytorium. Ważne: plik `settings.gradle.kts` ma leżeć bezpośrednio w katalogu głównym, a folder `.github` musi zostać przesłany.
4. Zapisz zmiany / wykonaj push na gałąź `main` albo `master`.
5. Otwórz zakładkę **Actions** w repozytorium. Przy pierwszym użyciu GitHub może poprosić o włączenie workflow.
6. Uruchom workflow **Build Yeti Player APK**. Automatycznie uruchomi się również po kolejnym pushu na `main` lub `master`.
7. Otwórz zakończone zadanie i w sekcji **Artifacts** pobierz `Yeti-Player-APK`.
8. Rozpakuj pobrany artefakt ZIP. W środku znajduje się `app-debug.apk`.

### Instalacja APK przez ADB

Otwórz terminal w folderze, w którym znajduje się `app-debug.apk`:

```powershell
adb devices
adb install -r .\app-debug.apk
```

Na liście `adb devices` projektor powinien mieć status `device`. Przy pierwszej instalacji Android może poprosić o zgodę na instalowanie aplikacji z używanego źródła.

## Kopiowanie wielu plików MP3/MP4 do projektora przez ADB

Yeti Player skanuje pliki z MediaStore. Użyj folderu:

```text
/sdcard/Movies/YetiPlayer/
```

### 1. Utwórz folder na projektorze

```powershell
adb shell mkdir -p /sdcard/Movies/YetiPlayer
```

### 2. Skopiuj pliki

Najwygodniej umieścić wszystkie pliki MP3 i MP4 w jednym folderze na komputerze, np. `C:\Media`, i wykonać:

```powershell
adb push "C:\Media\." "/sdcard/Movies/YetiPlayer/"
```

To kopiuje zawartość folderu `C:\Media` na projektor. Możesz też kopiować pliki pojedynczo:

```powershell
adb push "C:\Media\piosenka.mp3" "/sdcard/Movies/YetiPlayer/"
adb push "C:\Media\teledysk.mp4" "/sdcard/Movies/YetiPlayer/"
```

### 3. Sprawdź, czy pliki dotarły

```powershell
adb shell ls -lh /sdcard/Movies/YetiPlayer
```

W ZIP-ie jest też skrypt `copy-media-to-projector.ps1`. Po podłączeniu projektora przez ADB możesz jednym poleceniem skopiować wszystkie MP3 i MP4 z wybranego folderu oraz uruchomić indeksowanie:

```powershell
.\copy-media-to-projector.ps1 -SourceFolder "C:\Media"
```

Podmień `C:\Media` na folder z Twoimi plikami.

### 4. Odśwież indeks multimediów

Android zwykle sam indeksuje pliki w folderze `Movies`. Jeśli po skopiowaniu plików biblioteka jest pusta, wywołaj skaner dla każdego pliku. Przykład:

```powershell
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Movies/YetiPlayer/piosenka.mp3"
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Movies/YetiPlayer/teledysk.mp4"
```

Podmień nazwy na faktyczne nazwy skopiowanych plików. Następnie w Yeti Player wybierz przycisk odświeżania biblioteki.

### 5. Pierwsze uruchomienie

1. Otwórz Yeti Player z ekranu aplikacji Android TV.
2. Przyznaj dostęp do plików audio i wideo, jeśli system o to poprosi.
3. Poczekaj na skanowanie biblioteki lub użyj przycisku odświeżania.
4. Wybierz kafelek MP3 albo MP4.
5. MP4 odtworzy się bez obrazu. Użyj przycisku **WŁĄCZ** przy sekcji „Obraz wideo”, aby włączyć obraz.

## Przydatne polecenia ADB

Ponowne zainstalowanie APK:

```powershell
adb install -r .\app-debug.apk
```

Sprawdzenie folderu:

```powershell
adb shell ls -lah /sdcard/Movies/YetiPlayer
```

Uruchomienie aplikacji z ADB:

```powershell
adb shell monkey -p com.yetiplayer.tv.debug 1
```

Debug APK ma identyfikator pakietu `com.yetiplayer.tv.debug`.

## Struktura

```text
YetiPlayer/
├── .github/workflows/build-apk.yml
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/yetiplayer/tv/
│       │   ├── MainActivity.kt
│       │   ├── data/
│       │   │   ├── ArtworkRepository.kt
│       │   │   ├── MediaFile.kt
│       │   │   └── MediaRepository.kt
│       │   └── ui/YetiPlayerApp.kt
│       └── res/
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```
