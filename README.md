# jarvis-benzeri-ai-studio-asistan

Google AI Studio (Gemini) anahtarıyla çalışan, Türkçe konuşan, sesle yönetilen Jarvis benzeri asistan. Bilgisayarda tarayıcıda, telefonda Android uygulaması olarak çalışır.

![Jarvis ekranı](onizleme.png)

## Bilgisayarda çalıştırma

Python 3.9+ gerekir.

1. Sayfayı derle: `python3 kaynak/build.py`
2. `jarvis/baslat.bat` (Windows) ya da `jarvis/baslat.command` (Mac) dosyasını aç. Linux'ta: `python3 jarvis/jarvis.py`
3. [AI Studio'da anahtar oluştur](https://aistudio.google.com/apikey) ve açılan pencereye yapıştır.

Anahtar yalnızca tarayıcıda saklanır. Depoya anahtar ekleme.

## Android APK derleme

Java 17+, Android SDK `platforms/android-36` ve `build-tools/36.0.0` gerekir.

    SDK=/android/sdk/yolu ./jarvis-android/derle.sh

İlk derlemede `imza.jks` ve `imza-sifresi.txt` oluşur. İkisini güvenli bir yerde sakla: aynı anahtar olmadan uygulama güncellenemez. Git bu dosyaları yok sayar.

## Klasörler

- `kaynak/`: arayüz kodu ve derleme betikleri
- `jarvis/`: yerel sunucu ve bilgisayar komutları
- `jarvis-android/`: Android uygulaması
- `test/`: taklit Gemini ile Playwright testleri. Önce `python3 kaynak/android.py`, sonra `node test/masaustu.js`, `node test/ses-mobil.js`, `node test/android.js`

Saira yazı tipi SIL Open Font License ile dağıtılır (`kaynak/yazi-tipi/LICENSE`).
