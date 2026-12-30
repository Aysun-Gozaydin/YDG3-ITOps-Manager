# AI Test Ajanı Raporu

- Tarih: 28.12.2026 12:33
- Karşılaştırma: `05cb331cd4..HEAD` (1 commit, 1 dosya)
- **Sonuç: 1 sorun, aşama başarısız (çıkış kodu 1).**

## Kural sonuçları

Aşamanın kararını yalnızca bu bölüm verir.

| Kural | Sonuç | Ayrıntı |
|---|---|---|
| Kural 1 | GEÇTİ | Çalışmayı bırakan test yok. |
| Kural 2 | **KALDI** | Yeni service metodu hiç test edilmemiş: DepartmentService.isActive |
| Kural 3 | GEÇTİ | Kritik metotların dal kapsamı düşmedi. |
| Kural 4 | GEÇTİ | Kritik metotların hepsi test ediliyor. |

**Uyarılar (aşamayı durdurmaz)**

- Kritik olmayan 114 service metodu hiç test edilmemiş:
  - AssetService (13): addLocation, applyEditableFields, changeSharedDepartment, changeStatus, create, ensureManuallyChangeable, list, loadActiveDepartment, locations, myAssets, update, updateSpecs, validatePurchase
  - AssetSnapshots (3): location, of, previousLocation
  - AssetValidation (3): blank, hasSpecValues, validateSpecs
  - AssignmentService (6): acknowledge, byAsset, byEmployee, get, list, mine
  - AuthService (5): changePassword, loadUser, me, register, updateMyProfile
  - CatalogService (14): apply, categories, category, createCategory, createPurchase, createSupplier, find, findSupplier, purchase, purchases, supplier, suppliers, updateCategory, updateSupplier
  - DepartmentService (6): create, get, isActive, list, loadActive, update
  - EmployeeService (7): applyProfile, changeStatus, create, get, list, load, update
  - FaultService (6): createFault, getFault, isClosed, listFaults, snapshot, updateFault
  - HealthService (1): check
  - InsightService (3): assetRisk, departmentCosts, timeline
  - LastAdminGuard (1): ensureAnotherActiveAdmin
  - MaintenanceService (8): changeMaintenanceStatus, createMaintenance, getMaintenance, listMaintenance, loadMaintenance, maintenanceDetail, snapshot, updateMaintenance
  - MaintenanceSupport (2): money, requireAsset
  - NotificationService (8): audit, auditEntityTypes, generateNow, list, markAllRead, markRead, scheduledGenerate, unread
  - ReportService (8): costs, inventory, maintenance, me, overview, recentActivity, tickets, warranty
  - TicketService (7): assign, comment, get, list, loadVisible, triage, workload
  - UserService (9): activate, changeRole, changeStatus, create, get, list, load, now, update
  - WarrantyServiceRecordService (4): completeWarrantyService, createWarrantyService, listWarrantyServices, warrantyItem

## AI önerisi, doğrulanmadı

> Model `qwen3:4b-instruct`, sıcaklık 0, seed 42, `num_ctx` 4096. Bu bölüm pipeline kararını etkilemez. Model yanlış veya uydurma bilgi verebilir; her öneri kodla karşılaştırılmadan kullanılmamalı.

### 1. Yeni service metodu hiç test edilmemiş: DepartmentService.isActive

**Risk:** YÜKSEK (45.4 sn, 751 token)

Metot henüz test edilmemiş ve kayıtlı gereksinim yoktur. load(departmentId) metodu veya isActive() metodu içeriği test edilmemiştir. DepartmentService.isActive metodu, load ile birlikte çalışır, ancak load metodu ne yapacağı bilinmemektedir. Bu durum, departmentId null veya geçersiz olduğunda hata vermesi veya yanlış davranış göstermesi riskini artırır. Ayrıca, load metodu bir hata döndürürse, isActive() metodu bu hatayı görmez ve doğru davranış göstermez. Test kapsamı sıfır olduğundan, bu metotun davranışının her durumda kontrol edilmediği sonucu çıkarılır.

**Modelin koddan çıkardığı kurallar**

- load(departmentId) metodu, geçersiz veya null bir departmentId için davranışını belirtmemiştir.
- isActive() metodu, Department entity üzerindeki bir durum kontrolü yapar, ancak bu kontrolün doğruluğu ve kapsamı bilinmemektedir.
- Metot, departmentId null olursa, load metodu hata döndürürse, isActive() metodu hata döndürmez ve doğru sonucu vermez.
- load metodu, veri tabanından veri çekmezse, isActive() metodu yanlış bir değer döndürür.

**Önerilen test senaryoları**

| Senaryo | Verilen | Ne zaman | Beklenen |
|---|---|---|---|
| null departmentId ile metot çağrıldığında hata olup olmadığı | departmentId null değeridir | DepartmentService.isActive(null) | load metodu null değer için hata döndürmelidir. isActive() metodu bu hatayı yakalamalı ve false dönmelidir veya bir hata fırlatmalıdır. |
| geçersiz departmentId ile metot çağrıldığında davranış | departmentId geçersiz bir değerdir (örneğin, 9999) | DepartmentService.isActive(9999) | load metodu bu ID için veri bulamazsa, hata döndürmelidir. isActive() metodu bu durumda doğru sonucu vermelidir (örneğin false). |
| geçerli departmentId ile metot çağrıldığında doğru sonuç döndürülür mü? | departmentId geçerli bir değerdir | DepartmentService.isActive(1) | load metodu veri bulursa, entity'nin isActive() metodu doğru değer döndürmelidir. Bu durumda metot doğru sonucu dönmelidir. |
| load metodu hata fırlattığında metotun davranışını kontrol etmek | load metodu bir hata fırlatır | load(departmentId) bir hata fırlatır | isActive() metodu bu hatayı yakalamalı ve bir hata fırlatmalı veya default değer döndürmelidir. |


Model bellekten çıkarıldı (/api/ps ile doğrulandı).
