# Kart-Eşleşme 1.7 – Wi-Fi doğrulaması

Her iki cihazda da 1.7 sürümü yüklü ve uygulama açık olmalıdır.

1. İki cihazı aynı Wi-Fi ağına bağlayın.
2. Bir cihazda turuncu Eşleştir düğmesine basın; gerekirse karşı cihazı seçin.
3. İki ekrandaki eşleşme kodunu karşılaştırın ve iki cihazda onaylayın.
4. Bir kayıt seçin ve Gönder düğmesine basın. Alıcıda Al ve Kaydet ile kayıt yapılır.
5. Wi-Fi bağlantısını kesip yeniden bağlayın ve uygulamaları açın. Cihaz kimliği ve eşleşme anahtarları uygulama verilerinde saklanır; IP değişse de yeniden keşif yapılır.
6. Ters yönde gönderimi, uygulamayı kapatıp açmayı ve aynı isimli farklı kayıtları da kontrol edin.

Eşleşme bilgileri uygulama verileri silinmediği ve cihaz sertifikası değişmediği sürece korunur. 1.7 yeni protokol kullanır; iki uç da güncellenmelidir. Wi-Fi istemci izolasyonu/mDNS filtrelemesi varsa bağlantı kurulamayabilir. Hata mesajları artık TLS, cihaz bilgisi, Wi-Fi bağlantısı, eşleşme veya kayıt aktarımı aşamalarını belirtir. Fiziksel cihaz testleri gereklidir.

1.7 geçişinde eski RSA ağ kimliği bir kez değiştirilir; iki cihazda da bir kez yeniden eşleştirme yapılmalıdır. Kart kayıtları korunur. Yeni EC anahtarı Android KeyStore AES-GCM anahtarıyla şifreli saklanır; sonraki uygulama açılışlarında aynı kimlik yüklenir. TLS sertifika parmak izi doğrulaması korunur. JVM testleri gerçek TLS soket alışverişini ve yanlış parmak izinin reddedilmesini kontrol eder.
