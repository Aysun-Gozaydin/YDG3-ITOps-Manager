# AI Test Ajanı Raporu

- Tarih: 27.12.2026 14:56
- Karşılaştırma: `bb9c4f7639..HEAD` (4 commit, 8 dosya)
- **Sonuç: 1 sorun, aşama başarısız (çıkış kodu 1).**

## Kural sonuçları

Aşamanın kararını yalnızca bu bölüm verir.

| Kural | Sonuç | Ayrıntı |
|---|---|---|
| Kural 1 | GEÇTİ | Çalışmayı bırakan test yok. |
| Kural 2 | GEÇTİ | Testsiz yeni service metodu yok. |
| Kural 3 | GEÇTİ | Kritik metotların dal kapsamı düşmedi. |
| Kural 4 | **KALDI** | TicketService.create hiç test edilmemiş (satır 0/20, dal 0/18) |

**Uyarılar (aşamayı durdurmaz)**

- Kritik olmayan 114 service metodu hiç test edilmemiş:
  - AssetService (13): addLocation, applyEditableFields, changeSharedDepartment, changeStatus, create, ensureManuallyChangeable, list, loadActiveDepartment, locations, myAssets, update, updateSpecs, validatePurchase
  - AssetSnapshots (3): location, of, previousLocation
  - AssetValidation (3): blank, hasSpecValues, validateSpecs
  - AssignmentService (6): acknowledge, byAsset, byEmployee, get, list, mine
  - AuthService (5): changePassword, loadUser, me, register, updateMyProfile
  - CatalogService (14): apply, categories, category, createCategory, createPurchase, createSupplier, find, findSupplier, purchase, purchases, supplier, suppliers, updateCategory, updateSupplier
  - DepartmentService (5): create, get, list, loadActive, update
  - EmployeeService (7): applyProfile, changeStatus, create, get, list, load, update
  - FaultService (6): createFault, getFault, isClosed, listFaults, snapshot, updateFault
  - HealthService (1): check
  - InsightService (3): assetRisk, departmentCosts, timeline
  - LastAdminGuard (1): ensureAnotherActiveAdmin
  - MaintenanceService (8): changeMaintenanceStatus, createMaintenance, getMaintenance, listMaintenance, loadMaintenance, maintenanceDetail, snapshot, updateMaintenance
  - MaintenanceSupport (2): money, requireAsset
  - NotificationService (8): audit, auditEntityTypes, generateNow, list, markAllRead, markRead, scheduledGenerate, unread
  - ReportService (8): costs, inventory, maintenance, me, overview, recentActivity, tickets, warranty
  - TicketService (8): assign, comment, get, list, loadVisible, snapshot, triage, workload
  - UserService (9): activate, changeRole, changeStatus, create, get, list, load, now, update
  - WarrantyServiceRecordService (4): completeWarrantyService, createWarrantyService, listWarrantyServices, warrantyItem

## AI önerisi, doğrulanmadı

> Model `qwen3:4b-instruct`, sıcaklık 0, seed 42, `num_ctx` 4096. Bu bölüm pipeline kararını etkilemez. Model yanlış veya uydurma bilgi verebilir; her öneri kodla karşılaştırılmadan kullanılmamalı.

### 1. TicketService.create hiç test edilmemiş (satır 0/20, dal 0/18)

**Risk:** YÜKSEK (91.9 sn, 1161 token)

Kodda destek talebi cihaza bağlanabilir olma gereksinimi doğrulanmamıştır. Gereksinimde 'destek talebi bir cihaza bağlanabilir, zorunlu değildir' belirtildiği için bu durum doğrulama yapılmamıştır. Ayrıca, çalışanın sadece kendine ait cihazı bağlayabilmesi gereksinimi, cihazın aktif olarak atandığı kontrolü yaparken, cihazın mevcut olup olmadığı ve atandığı durumun doğrulandığı kontrol yapılmıştır. Ancak, cihazın olup olmadığına dair bir doğrulama yapılmışsa da, cihazın atandığı durumun doğrulanması, kullanıcıya ait olup olmadığına bağlı olarak yapılmıştır. Bu durumda, cihazın mevcut olup olmadığına dair bir kontrol yapılmıştır ama cihazın atandığı durumun doğrulanması, çalışanın kendi cihazını bağlayabilmesi gereksinimine uygun olmayabilir. Ayrıca, test kapsamı tamamen boş (JaCoCo: 0/20) olduğu için, metotun her bir dalının çalışıp çalışmadığı, hataların oluşup oluşmadığı, kullanıcı girişlerinin doğru şekilde işlendiği kontrol edilmemiştir. Bu, test eksikliği ile birlikte, güvenlik ve işlevsel riski yüksek olabilir.

**Modelin koddan çıkardığı kurallar**

- Kullanıcı, destek talebi oluştururken cihaza bağlanabilir olma gereksinimi doğrulanmamıştır.
- Cihazın mevcut olup olmadığı kontrol edilir, ancak cihazın aktif olarak atandığı kontrol yapılmıştır.
- Kullanıcı, yalnızca kendine ait cihazı bağlayabilir olması gereksinimi, cihazın atandığı durumun doğrulanmasıyla karşılanmıştır.
- Öncelik belirleme, yalnızca BT personeli tarafından yapılabilir kontrolü yapılmıştır ama çalışanın BT personeli olup olmadığı kontrol edilmemiştir.
- Talep oluşturulurken, cihazın olup olmadığına dair bir doğrulama yapılmıştır ama cihazın atandığı durumun doğrulanması, çalışanın kendi cihazını bağlayabilmesi gereksinimine uygun olmayabilir.

**Önerilen test senaryoları**

| Senaryo | Verilen | Ne zaman | Beklenen |
|---|---|---|---|
| Cihaz ID'si belirtilmişse, cihaz mevcut olmalı | Bir kullanıcı, destek talebi oluştururken cihaz ID'si belirtilir. | assetRepository.existsById(r.assetId()) döndürmez | Cihaz mevcut değilse, 'Cihaz bulunamadı' hata mesajı dönmelidir. |
| Cihaz mevcut ise, kullanıcıya ait olmalı | Bir kullanıcı, destek talebi oluştururken cihaz ID'si belirtilir. | assetRepository.isActivelyAssignedTo(r.asset-Id(), me) döndürmez | Kullanıcı, cihazın kendine ait olup olmadığı doğrulanmalı ve ait değilse 'Talebe yalnızca size zimmetli bir cihazı bağlayabilirsiniz' hata mesajı dönmelidir. |
| Kullanıcı BT personeli değilse, öncelik belirleme engellenmeli | Bir kullanıcı, destek talebi oluştururken cihaz ID'si belirtilir. | caller.isEmployee() == false ve r.priority() != null | r.priority() != null ise, 'Öncelik yalnızca BT personeli tarafından belirlenir' hata mesajı dönmelidir. |
| Cihaz ID'si belirtilmemişse, cihaz kontrolü yapılmamalı | Bir kullanıcı, destek talebi oluştururken cihaz ID'si belirtilmez. | r.assetId() == null | Cihaz kontrolü yapılmamalı ve talep oluşturulmalı. |
| Talep oluşturulurken, tüm alanlar doldurulmalı | Bir kullanıcı, destek talebi oluştururken cihaz ID'si belirtilir. | r.title(), r.description(), r.ticketType(), r.category(), r.priority() ve r.assetId() doldurulmuş | Talep başarıyla oluşturulmalı ve tüm alanlar doğru doldurulmalı. |


Model bellekten çıkarıldı (/api/ps ile doğrulandı).
