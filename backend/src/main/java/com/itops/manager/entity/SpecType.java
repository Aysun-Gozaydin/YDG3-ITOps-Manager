package com.itops.manager.entity;

/**
 * asset_categories.spec_type değerleri. Veritabanında PostgreSQL ENUM değil,
 * VARCHAR(20) + CHECK (ck_asset_categories_spec_type). Java'da @Enumerated(EnumType.STRING) ile
 * adıyla saklanır; buradaki adlar CHECK listesiyle birebir aynı olmalıdır.
 */
public enum SpecType {
    COMPUTER,
    PRINTER,
    NETWORK,
    MONITOR,
    NONE
}
