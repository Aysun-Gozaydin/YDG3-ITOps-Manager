# AI Test Ajanı Raporu, 6b: senaryolar

Tarih: 28.12.2026 13:05

**17/17 senaryo çalıştı: 14 uyumlu, 3 insan kontrolü bekliyor, 0 sunucu hatası; 1 senaryo geçersiz. Çıkış kodu 0.**

> Senaryoları ve beklenen sonuçları model yazdı, doğrulanmadı. Uyuşmazlık uygulama hatası da olabilir, modelin yanlış beklentisi de; hattı durdurmaz. Hattı yalnızca 5xx veya ajanın çalışamaması durdurur.

## Çalıştırılan senaryolar

| # | Gereksinim | Senaryo | Beklenen | Gerçek | Kod ve mesaj | Sonuç | Modelin gerekçesi |
|---|---|---|---|---|---|---|---|
| 1 | Zimmet 1 | cihaz=BOSTA, islem=cihaz_zimmetle, rol=CALISAN | RED | RED | 403 Bu işlem için yetkiniz yok | Uyumlu | CALISAN rolündeki kişi zimmet işlemi yapamaz; yalnızca Admin ve BT personeli yetkisi vardır. |
| 2 | Zimmet 1 | cihaz=CALISANDA, islem=cihaz_zimmetle, rol=CALISAN | RED | RED | 403 Bu işlem için yetkiniz yok | Uyumlu | Cihaz şu anda CALISAN rolündeki kişiye zimmetli olduğu için, aynı kişiye zimmetleme işlemi yapılamaz; çalışan yetkisi yoktur. |
| 3 | Zimmet 1 | cihaz=CALISANDA, islem=cihaz_iade_al, rol=CALISAN | RED | RED | 403 Bu işlem için yetkiniz yok | Uyumlu | Çalışan, iade işlemi yapamaz; yalnızca Admin ve BT personeli yetkisi vardır. |
| 4 | Zimmet 1 | cihaz=CALISANDA, islem=cihaz_iade_al, rol=ADMIN | KABUL | KABUL | 200  | Uyumlu | Admin, cihazın şu anki sahibine (calisan) ait olduğunu bilir ve iade işlemi yapabilir. |
| 5 | Zimmet 2 | cihaz=BASKASINDA, islem=cihaz_iade_al, rol=CALISAN | RED | RED | 403 Bu işlem için yetkiniz yok | Uyumlu | İade işlemi, cihazın başka bir kişiye ait olduğu durumda yapılamaz; iade yetkisi yalnızca Admin ve BT personelindedir. |
| 6 | Talep 1 | cihaz=CALISANDA, islem=talep_ac, oncelik=VAR, rol=CALISAN | KABUL | RED | 403 Öncelik yalnızca BT personeli tarafından belirlenir | Beklenmeyen davranış, insan kontrol etmeli (beklenen ile gerçek farklı) | Çalışan, kendi cihazına zimmetli olduğu için talep açabilir ve cihaz bağlanabilir. |
| 7 | Talep 4 | cihaz=BASKASINDA, islem=talep_ac, oncelik=YOK, rol=CALISAN | RED | RED | 403 Talebe yalnızca size zimmetli bir cihazı bağlayabilirsiniz | Uyumlu | Çalışan, başka bir kişiye zimmetli cihaz kullanıyor; kendi cihazına bağlanamaz ve talep açamaz. |
| 8 | Talep 1 | cihaz=BOSTA, islem=talep_ac, oncelik=VAR, rol=CALISAN | KABUL | RED | 403 Öncelik yalnızca BT personeli tarafından belirlenir | Beklenmeyen davranış, insan kontrol etmeli (beklenen ile gerçek farklı) | Cihaz kimseye zimmetli değil; çalışan bu cihazı bağlayabilir ve talep açabilir. |
| 9 | Talep 5 | aciklama=VAR, islem=talep_kapat, rol=ADMIN | KABUL | KABUL | 200  | Uyumlu | Talep kapanış açıklaması zorunludur ve aciklama VAR ise kapanış açıklaması yazılabilir. |
| 10 | Talep 5 | aciklama=YOK, islem=talep_kapat, rol=ADMIN | RED | RED | 400 Kapanış açıklaması zorunludur | Uyumlu | Talep kapanış açıklaması zorunludur ve aciklama YOK ise kapanış açıklaması yazılamaz, bu kural bozulur. |
| 11 | Talep 5 | aciklama=VAR, islem=talep_kapat, rol=CALISAN | KABUL | RED | 403 Bu işlem için yetkiniz yok | Beklenmeyen davranış, insan kontrol etmeli (beklenen ile gerçek farklı) | Talep kapanış açıklaması zorunludur ve aciklama VAR ise kapanış açıklaması yazılabilir. |
| 12 | Yetki 1 | cihaz=BOSTA, islem=cihaz_goruntule, rol=ADMIN | KABUL | KABUL | 200  | Uyumlu | Gereksinim 1: Admin ve BT personeli bütün cihazları görebilir. |
| 13 | Yetki 2 | cihaz=CALISANDA, islem=cihaz_goruntule, rol=CALISAN | KABUL | KABUL | 200  | Uyumlu | Gereksinim 2: Çalışan yalnızca kendisine zimmetli cihazları görebilir; başkasının verisini göremez. Ancak Admin ve BT personeli tüm cihazları görebilir. |
| 14 | Yetki 2 | cihaz=BASKASINDA, islem=cihaz_goruntule, rol=CALISAN | RED | RED | 403 Yalnızca size zimmetli cihazları görebilirsiniz | Uyumlu | Gereksinim 2: Çalışan başkasının verisini göremez; bu durumda cihazın durumu BASKASINDA ise, çalışanın verisine erişimi yoktur. |
| 15 | Yetki 3 | cihaz=BOSTA, islem=konum_degistir, rol=ADMIN | KABUL | KABUL | 201  | Uyumlu | Admin ve BT personeli bütün cihazları görebilir, bu nedenle BOSTA cihazının konumunu değiştirmek için izin vardır. |
| 16 | Yetki 2 | cihaz=CALISANDA, islem=konum_degistir, rol=CALISAN | RED | RED | 403 Bu işlem için yetkiniz yok | Uyumlu | Çalışan yalnızca kendisine zimmetli cihazları görebilir; başkasının verisini göremez, bu nedenle konumunu değiştirmeye izin yoktur. |
| 17 | Yetki 3 | cihaz=BASKASINDA, islem=konum_degistir, rol=ADMIN | KABUL | KABUL | 201  | Uyumlu | Admin ve BT personeli bütün cihazları görebilir, bu nedenle BASKASINDA cihazın konumunu değiştirmek için izin vardır. |

## Geçersiz sayılan senaryolar (çalıştırılmadı)

- Zimmet: `cihaz=BOSTA, islem=cihaz_zimmetle, rol=CALISAN`. Neden: tekrar: aynı işlem, rol ve durum daha önce var

## Denenmeyen durumlar

**Hiç denenmeyen rol: BT. 63 geçerli birleşimden 17 tanesi denendi.**

Yalnızca bilgi; çıkış kodunu değiştirmez.

| İşlem | Rol | Denenen | Denenmeyen durumlar |
|---|---|---|---|
| cihaz_zimmetle | ADMIN | 0/3 | cihaz=BOSTA; cihaz=CALISANDA; cihaz=BASKASINDA |
| cihaz_zimmetle | BT | 0/3 | cihaz=BOSTA; cihaz=CALISANDA; cihaz=BASKASINDA |
| cihaz_zimmetle | CALISAN | 2/3 | cihaz=BASKASINDA |
| cihaz_iade_al | ADMIN | 1/2 | cihaz=BASKASINDA |
| cihaz_iade_al | BT | 0/2 | cihaz=CALISANDA; cihaz=BASKASINDA |
| cihaz_iade_al | CALISAN | 2/2 | - |
| talep_ac | ADMIN | 0/8 | oncelik=VAR, cihaz=YOK; oncelik=VAR, cihaz=BOSTA; oncelik=VAR, cihaz=CALISANDA; oncelik=VAR, cihaz=BASKASINDA; oncelik=YOK, cihaz=YOK; oncelik=YOK, cihaz=BOSTA; oncelik=YOK, cihaz=CALISANDA; oncelik=YOK, cihaz=BASKASINDA |
| talep_ac | BT | 0/8 | oncelik=VAR, cihaz=YOK; oncelik=VAR, cihaz=BOSTA; oncelik=VAR, cihaz=CALISANDA; oncelik=VAR, cihaz=BASKASINDA; oncelik=YOK, cihaz=YOK; oncelik=YOK, cihaz=BOSTA; oncelik=YOK, cihaz=CALISANDA; oncelik=YOK, cihaz=BASKASINDA |
| talep_ac | CALISAN | 3/8 | oncelik=VAR, cihaz=YOK; oncelik=VAR, cihaz=BASKASINDA; oncelik=YOK, cihaz=YOK; oncelik=YOK, cihaz=BOSTA; oncelik=YOK, cihaz=CALISANDA |
| talep_kapat | ADMIN | 2/2 | - |
| talep_kapat | BT | 0/2 | aciklama=VAR; aciklama=YOK |
| talep_kapat | CALISAN | 1/2 | aciklama=YOK |
| cihaz_goruntule | ADMIN | 1/3 | cihaz=CALISANDA; cihaz=BASKASINDA |
| cihaz_goruntule | BT | 0/3 | cihaz=BOSTA; cihaz=CALISANDA; cihaz=BASKASINDA |
| cihaz_goruntule | CALISAN | 2/3 | cihaz=BOSTA |
| konum_degistir | ADMIN | 2/3 | cihaz=CALISANDA |
| konum_degistir | BT | 0/3 | cihaz=BOSTA; cihaz=CALISANDA; cihaz=BASKASINDA |
| konum_degistir | CALISAN | 1/3 | cihaz=BOSTA; cihaz=BASKASINDA |

## Gereksinimlerin kaynağı

| No | Modele giden cümle | Kaynak | Belgedeki ifade |
|---|---|---|---|
| Zimmet 1 | Zimmet ve iade işlemlerini Admin ve BT personeli yapar; çalışan yapamaz. | docs/VERITABANI_TASARIMI.md bölüm 4 (yetki tablosu) | \| Cihaz, zimmet, iade, talep atama, bakım, garanti, satın alma \| Evet \| Evet |
| Zimmet 2 | İade yetkisi yalnızca Admin ve BT personelindedir. | CLAUDE.md bölüm 3, Zimmet | İade yetkisi yalnızca Admin/BT. |
| Zimmet 3 | Bir cihazın aynı anda en fazla bir aktif zimmeti olur. | CLAUDE.md bölüm 3, Zimmet | Bir cihazın aynı anda en fazla bir aktif zimmeti olur. |
| Talep 1 | Admin, BT personeli ve çalışan destek talebi açabilir. | docs/VERITABANI_TASARIMI.md bölüm 4 (yetki tablosu) | \| Talep açma, yorum, kendi cihazlarını/zimmetlerini görme \| Evet \| Evet \| Yalnızca kendi verisi \| |
| Talep 2 | Talep önceliğini Admin ve BT personeli belirler; çalışan belirleyemez. | docs/VERITABANI_TASARIMI.md bölüm 4 (yetki tablosu) | \| Talep önceliği belirleme \| Evet \| Evet \| Hayır \| |
| Talep 3 | Talep bir cihaza bağlanabilir, zorunlu değildir. | CLAUDE.md bölüm 3, Destek talebi | cihaza bağlanabilir (zorunlu değil) |
| Talep 4 | Çalışan talebe yalnızca kendine zimmetli cihazı bağlayabilir. | CLAUDE.md bölüm 7c | talebe yalnızca kendine zimmetli cihazı bağlar |
| Talep 5 | Talebi kapatırken kapanış açıklaması zorunludur. | CLAUDE.md bölüm 3, Destek talebi | Kapatırken çözüm/kapanış açıklaması zorunlu. |
| Talep 6 | Talebi Admin ve BT personeli kapatır. | CLAUDE.md bölüm 2 (Admin: her şey; BT Personeli) | talep çözme/kapatma |
| Yetki 1 | Admin ve BT personeli bütün cihazları görebilir. | CLAUDE.md bölüm 2 (Admin: her şey; BT Personeli) | kurum genelinde cihaz ve talep yönetimi |
| Yetki 2 | Çalışan yalnızca kendisine zimmetli cihazları görebilir; başkasının verisini göremez. | CLAUDE.md bölüm 2, Çalışan | Başkasının verisini göremez. |
| Yetki 3 | Cihaz konumunu yalnızca Admin değiştirebilir. | CLAUDE.md bölüm 2, Admin | cihaz konumu değiştirme (yalnızca Admin) |

## Model

- cihaz_zimmetle: 3 senaryo, 31 sn, 326 token.
- cihaz_iade_al: 3 senaryo, 13 sn, 297 token.
- talep_ac: 3 senaryo, 14 sn, 323 token.
- talep_kapat: 3 senaryo, 13 sn, 297 token.
- cihaz_goruntule: 3 senaryo, 15 sn, 336 token.
- konum_degistir: 3 senaryo, 15 sn, 327 token.
- Model bellekten çıkarıldı (/api/ps ile doğrulandı).
