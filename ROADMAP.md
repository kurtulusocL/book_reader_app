# Sesli Kitap / Audiobook / Audiolibro — Yol haritası

Son güncelleme: 2026-10-18. Paket: `com.kurtulusocl.bookreader`.

## Yapılanlar (derlendi, telefonda denendi; ayrıntı için README)

- Temel: PDF/EPUB/TXT okuma, sayfaya git, kitapta ara, yer imleri, bölüm listesi, uyku zamanlayıcısı, tema (Sistem/Açık/Koyu), arka plan dinleme (wake lock + pil ayarı yardımı).
- Girdi: "Birlikte aç" ve "Paylaş" ile dosya ekleme; paylaşılan metni kitap olarak ekleme (yalnızca bağlantı paylaşılırsa uyarı); DOCX desteği.
- Okuma: cümleye dokunarak başlama; kulaklık tek/çift/üç basış (ayar: açma-kapama ve basış süresi); telaffuz listesi (tüm dillerde geçerli).
- PDF okuma kalitesi: üstbilgi/altbilgi atlama, dipnot atlama, URL atlama (her biçimde); üçü Ayarlar'da ayrı ayrı açılıp kapanır.
- Kütüphane: yazar adı, gerçek kapak, sıralama (son dinlenen, eklenme, ad, yazar; artan/azalan), arama (ad ve yazar), "Bitti" işareti ve süzgeç, kalan süre tahmini. Veritabanı sürüm 4.
- Aynı adlı kitaplara tarih eki (`Kitap_2026-10-18`).
- Aramada harf eşitleme: kütüphane ve kitap içi aramada ş/s, ç/c, ğ/g, ö/o, ü/u ve ı/İ/i eşit sayılır ("ayse" yazınca "Ayşe" bulunur).
- Yedekleme: konum, yer imi, Bitti işareti, ayarlar tek JSON dosyasında; yeri sistem dosya seçicisiyle seçilir (telefon, SD kart, Drive); kitap henüz yokken de geri yüklenir.
- Ana ekran widget'ı: kapak, oynat/duraklat, önceki/sonraki cümle, kitaplığı aç; "kaldığın yerden devam".

## Kalan işler

- **Perde (pitch) ayarı** (plan madde 11): hız gibi bir kaydırıcı. TTS motoru destekliyorsa çalışır, bazı motorlarda etkisi az olabilir. Yapılmadı, istenmedi.
- **Android Auto** (plan madde 17): medya tarayıcı servisi (MediaBrowserService) + araç ekranında kitap listesi. Konuşuldu, karar verilmedi; yayın şartları bitmeden başlanmaması önerildi. Resmi sayfadan yalnızca manifest kısmı doğrulandı; araç için dikkat dağıtmama kuralları, Play inceleme şartları ve test aracı uygulamadan önce resmi dokümandan doğrulanacak.
- **Telefonda denenecek:** İspanyolca iki varyant (İspanya ve Latin Amerika metni; README test 29). Yapıldı ama henüz denenmedi.
- **Telaffuz açıklamasındaki tırnak:** İngilizce ve Türkçe `pronunciation_message` metninde "Dr." ve "Doktor" kaçışsız çift tırnakla yazılı; Android kaynak belgesine göre bu tırnaklar ekranda görünmez (`\"` ile yazılmalı). Düzeltilmedi; ekranda tırnaksız görünüyorsa iki dosyada düzeltilecek.
- Aşağıdaki "Yayın için zorunlu olanlar" listesi.
- Öneri (sıra): reklam kütüphanesi → gizlilik politikası → imzalı release ve R8 denemesi → kapalı test (14 gün sürdüğü için erken başlatılmalı) → mağaza sayfası. İspanyolca okuması ve cihaz testleri bu sırada paralel yürüyebilir.

## Yayın için zorunlu olanlar

Bunlar yayından önce bitmeli. Hiçbiri henüz yapılmadı.

- [ ] **Reklam (AdMob) + onay (UMP):** AB/Birleşik Krallık kullanıcıları için onay formu (UMP SDK) gerekir; onay yoksa kısıtlı reklam gösterilir. Reklam kütüphanesinin sürümü/lisansı eklenmeden önce kontrol edilecek.
- [ ] **Gizlilik politikası:** Herkese açık bir adreste yayınlanmış olmalı (Play Console ve AdMob ister). Uygulama internete kitap göndermiyor; reklam SDK'sının topladığı veriler yazılmalı.
- [ ] **Play Console "Veri güvenliği" ve içerik derecelendirme formları.**
- [ ] **İmzalı release derlemesi:** keystore oluşturulup güvenli yedeklenecek (kaybedilirse güncelleme yayınlanamaz). Release'te R8 (`optimization { enable = true }`) açık; **henüz hiç denenmedi** — Room, Pdfium ve ayarlar release'te test edilmeli.
- [ ] **Kapalı test:** Yeni kişisel geliştirici hesaplarında üretime başvurmadan önce en az 12 test kullanıcısı 14 gün kesintisiz kapalı testte olmalı (Play Yardım sayfasından doğrulandı). Kayıt ücreti 25 $ ve tek sefer (Google Play Console yardım sayfasından doğrulandı).
- [ ] **Mağaza sayfası:** başlık, kısa/uzun açıklama (tr, en, İspanyolca için `es-ES` ve `es-419` ayrı), ekran görüntüleri, simge ve öne çıkan görsel.
- [ ] **İspanyolca metinlerin anadili konuşan biri tarafından okunması:** İspanya ve Latin Amerika metni ayrı ayrı; ikisi de şu an Claude çevirisi. Latin Amerika'da kelimeler ülkeye göre değişir; okuyan kişinin hangi ülkeden olduğu not edilmeli.
- [ ] **Gerçek cihaz testleri:** farklı Android sürümleri/markalar (özellikle pil tasarrufu agresif olanlar: Huawei, Xiaomi, Oppo), büyük PDF/EPUB, TXT kodlamaları.
- [ ] **Veritabanı geçişi:** sürüm 4 telefonlarda çalışıyor. Yayından sonra şema her değiştiğinde (sürüm 5…) önceki sürümün üstüne kurup verinin (konum, yer imi, Bitti işareti) korunduğu denenecek. Debug imzalı sürümün üstüne release imzalı sürüm kurulamaz (imza farklı); release denenirken önce debug sürümü silinmeli.
- [ ] **Telif notu:** uygulama kitap içermiyor; kullanıcı kendi dosyasını ekliyor. Mağaza metninde bu açık yazılmalı.

### Sonraki sürüm için bekletilenler

Bilerek ertelendi (karar: kullanıcı).

- **Kulaklık uzun basışı:** yapılmadı. (Açma/paylaşma ve tek/çift/üç basış yapıldı.)
- **Çeviri:** Kitabı başka dilde okutmak için çeviri. Araştırma notu: Google ML Kit çevirisinin ticari kullanım/atıf koşulları ve Kotlin sürümüyle uyumu bu oturumda doğrulanmadı; karar verilmeden önce kontrol edilmeli.
- **OCR (taranmış PDF):** Yapılmayacak; metni olmayan sayfalar atlanıyor.
- **Metin boyutu ayarı:** Gerekmiyor (PDF boyutuna güveniliyor).

## Araştırma: daha doğal sesler (cihaz dışı / sinir ağı sesleri)

Sonuç: **şimdilik yapılmayacak.** Gerekçeler (bu oturumda kaynaklardan bakıldı):

1. **Türkçe lisans engeli.** Piper sesleri listesinde Türkçe için yalnızca `dfki` kalmış (diğer iki ses katılımcıların isteğiyle kaldırılmış). `dfki` model kartı veri kümesini **CC BY-NC-SA 4.0** (ticari olmayan) olarak gösteriyor; reklamlı bir uygulamada kullanılamaz.
2. **Hız.** sherpa-onnx (Apache-2.0, Android destekli) belgelerinde Android için hız (RTF) değeri yok; yalnızca Raspberry Pi 4 için tablolar var (örnek model: RTF 0,35–0,81). Telefonun işlemcisi bundan zayıfsa, dünkü "çok yavaş" gözlemin tutarlı olduğu düşünülür. Kendi telefonunda ölçüm yapılmadan karar verilmemeli.
3. **espeak-ng (GPL) sorusu — doğrulanmadı.** Piper tabanlı modellerin metni seslendirme öncesi çözümlemek için espeak-ng verisini kullandığını biliyorum, ancak bu verinin lisansının kapalı kaynak/reklamlı uygulamaya etkisi bu oturumda doğrulanmadı. Bu yol seçilirse önce hukuki/lisans kontrolü gerekir.
4. Ayrıca APK boyutu artar (her dil için onlarca MB model).

Mevcut yol: Uygulama, kitabın diline uyan ve telefona kurulu sesleri "Ses ve dil" penceresinde listeliyor. Kullanıcı Google/Samsung gibi kendi motorundan daha iyi ses indirirse uygulama onu kullanabiliyor — lisans veya boyut yükü olmadan.
