# AI Test Ajanı Raporu

- Tarih: 28.12.2026 13:03
- Karşılaştırma: `4af10031b7..HEAD` (2 commit, 5 dosya)
- **Sonuç: sorun yok (çıkış kodu 0).**

## Kural sonuçları

Aşamanın kararını yalnızca bu bölüm verir.

| Kural | Sonuç | Ayrıntı |
|---|---|---|
| Kural 1 | GEÇTİ | Çalışmayı bırakan test yok. |
| Kural 2 | GEÇTİ | Testsiz yeni service metodu yok. |
| Kural 3 | GEÇTİ | Kritik metotların dal kapsamı düşmedi. |
| Kural 4 | GEÇTİ | Kritik metotların hepsi test ediliyor. |

**Uyarılar (aşamayı durdurmaz)**

- Kritik olmayan 113 service metodu hiç test edilmemiş:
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
  - TicketService (7): assign, comment, get, list, loadVisible, triage, workload
  - UserService (9): activate, changeRole, changeStatus, create, get, list, load, now, update
  - WarrantyServiceRecordService (4): completeWarrantyService, createWarrantyService, listWarrantyServices, warrantyItem

## AI önerisi, doğrulanmadı

> Model `qwen3:4b-instruct`, sıcaklık 0, seed 42, `num_ctx` 4096. Bu bölüm pipeline kararını etkilemez. Model yanlış veya uydurma bilgi verebilir; her öneri kodla karşılaştırılmadan kullanılmamalı.

Model çağrılmadı: yorumlanacak sorun yok.
