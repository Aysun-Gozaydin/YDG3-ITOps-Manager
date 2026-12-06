-- =====================================================================
-- ITOps Manager | 99_drop_all.sql
--
-- !!! YALNIZCA GELİŞTİRME ORTAMI İÇİN !!!
-- Bu dosya 22 tablonun, 9 view'ın ve tüm fonksiyonların TÜMÜNÜ ve içindeki TÜM VERİYİ siler.
-- Amacı, geliştirme sırasında şemayı sıfırdan kurabilmektir (01..05 dosyalarını yeniden
-- çalıştırmadan önce). Normal kurulumun parçası DEĞİLDİR; gerçek veri bulunan bir
-- veritabanında ASLA çalıştırmayın. (audit_logs trigger'ı TRUNCATE'i engeller; DROP engellenmez.)
--
-- View'lar -> tablolar (FK bağımlılığının tersi; CASCADE index/trigger'ları da siler) -> fonksiyonlar.
-- =====================================================================
DROP VIEW IF EXISTS v_active_assignments, v_open_tickets, v_warranty_status,
    v_department_asset_distribution, v_asset_current_location, v_maintenance_schedule,
    v_maintenance_due_by_interval, v_it_staff_workload, v_repeated_faults;

DROP TABLE IF EXISTS
    audit_logs, notifications, warranty_service_records, maintenance_status_history,
    maintenance_records, fault_records, ticket_status_history, ticket_comments, support_tickets,
    assignments, asset_location_history, monitor_specs, network_device_specs, printer_specs,
    computer_specs, assets, asset_categories, purchases, suppliers, users, employees, departments
    CASCADE;

DROP FUNCTION IF EXISTS
    fn_asset_total_maintenance_cost(INTEGER), fn_ticket_resolution_time(INTEGER),
    fn_assign_asset(INTEGER, INTEGER, INTEGER, VARCHAR, VARCHAR),
    fn_return_asset(INTEGER, INTEGER, VARCHAR, VARCHAR, VARCHAR),
    fn_transfer_asset(INTEGER, INTEGER, INTEGER, VARCHAR, VARCHAR),
    fn_generate_due_notifications(DATE),
    fn_set_updated_at(), fn_block_modification(), fn_block_delete(), fn_assert_it_staff(INTEGER),
    fn_check_asset_consistency(INTEGER), fn_ctrg_asset_consistency(), fn_assets_guard(),
    fn_assignments_before_insert(), fn_assignments_after_insert(), fn_assignments_guard_update(),
    fn_assignments_after_return(), fn_maintenance_guard(), fn_maintenance_sync_asset(),
    fn_maintenance_history(), fn_tickets_guard(), fn_tickets_history(), fn_tickets_notify(),
    fn_employees_deactivate(), fn_users_guard(), fn_location_close_previous(), fn_location_guard(),
    fn_warranty_service_guard();
