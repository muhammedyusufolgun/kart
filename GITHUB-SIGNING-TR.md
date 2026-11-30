# Kalıcı yayın imzası — Kart-Eşleşme

Unutma örnek derlemesi de standart Debug APK üretmektedir. Debug imzası Google Play Protect onayı değildir. Kart-Eşleşme'nin mevcut kaynak kodu ve hedef API seviyesi korunmaktadır.

## GitHub üzerinden kurulum (hesap sahibi)

1. Kişisel bir Codespace açın: https://github.com/codespaces/new?repo=muhammedyusufolgun/kart
2. Terminalde `bash tools/setup-signing.sh` komutunu çalıştırın. GitHub CLI ve JDK gerekir. Gerekirse `gh auth login` ile kendi hesabınızda yetki verin.
3. Özel anahtarın güvenli yedeğini alın. Codespace kalıcı bir anahtar kasası değildir. Komut, anahtarı açık depoya yazmaz; hesap sahibinin onayından sonra Actions Secrets alanına aktarır.
4. Yeni Actions çalıştırmasında Kart-Eslesme-release paketinde imzalı APK, AAB, SHA256 ve imza/izin raporları bulunur.

Mevcut yayın anahtarını değiştirmeyin. Farklı imzalı eski uygulama üzerine güncelleme kurulamayabilir. Mevcut kayıtlarınızı koruyun.

Google Play Protect sınıflandırması Google tarafından yapılır. Kalıcı imza tek başına engeli kaldırmaz. Gerekirse Google'ın resmi inceleme ve geliştirici kayıt süreçlerini kullanın.
- https://developers.google.com/android/play-protect/warning-dev-guidance
- https://developer.android.com/developer-verification
- https://support.google.com/googleplay/android-developer/answer/9844679
