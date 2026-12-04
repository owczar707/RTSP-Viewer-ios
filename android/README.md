# RTSP Viewer – Android

Wersja na Androida (od 8.0, w tym Android 12) z tymi samymi funkcjami co aplikacja na iOS:
zapisane strumienie z nazwami i loginem, dźwięk, RTP przez TCP, bufor 0,8 s, nadrabianie
opóźnienia (1,5× / 2× / 3×, przeskok do „na żywo” przy 12 s lub gdy przyspieszenie nie pomaga),
automatyczne wznawianie połączenia, zoom (szczypanie, dwukrotne stuknięcie), pełny ekran
z automatycznym obrotem, ikony stanu, bateria (co do 1%) i siła sygnału Wi-Fi w pełnym ekranie
oraz przycisk ponownego połączenia.

Odtwarzanie: [Media3 ExoPlayer](https://developer.android.com/media/media3/exoplayer) z modułem RTSP.
Interfejs: Jetpack Compose. Hasła: szyfrowane kluczem AES w Android Keystore.

## Budowanie

GitHub Actions (`.github/workflows/build-apk.yml`) buduje podpisany plik APK przy każdej zmianie
w folderze `android/`. Gotowy plik: zakładka *Actions* → *Build APK* → artefakt `RTSPViewer-android-apk`.

Podpis pochodzi z dwóch sekretów repozytorium (*Settings → Secrets and variables → Actions*):

| Sekret | Zawartość |
|---|---|
| `RTSPVIEWER_KEYSTORE_BASE64` | plik `release.jks` zakodowany w Base64 |
| `RTSPVIEWER_KEYSTORE_PASSWORD` | hasło do klucza (alias `rtspviewer`) |

Każda wersja musi być podpisana tym samym kluczem – tylko wtedy aktualizacja instaluje się na
poprzednią bez utraty zapisanych kamer. Bez sekretów build używa jednorazowego klucza testowego.

Lokalnie (JDK 17 + Android SDK z platformą 35): `gradlew assembleDebug`.

## Instalacja na telefonie

Pobierz APK na telefon i otwórz go. Android poprosi o zgodę na instalowanie aplikacji z tego
źródła (np. z przeglądarki lub menedżera plików) – zezwól. Aplikacja działa bez ograniczeń
czasowych, nie wymaga odświeżania.
