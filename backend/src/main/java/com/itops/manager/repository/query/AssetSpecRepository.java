package com.itops.manager.repository.query;

import com.itops.manager.dto.AssetDtos.SpecRequest;
import com.itops.manager.entity.SpecType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSetMetaData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Teknik özellik tabloları (computer_specs, printer_specs, network_device_specs, monitor_specs).
 * Cihaz başına 0..1 satır (PK = asset_id); yazma "INSERT ... ON CONFLICT (asset_id) DO UPDATE" (upsert).
 * IP/MAC sütunları INET/MACADDR olduğu için CAST ile yazılır. Yanlış türdeki tabloya yazma girişimini
 * (asset_id, spec_type) bileşik FK'si DB'de engeller.
 */
@Repository
public class AssetSpecRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public AssetSpecRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static String table(SpecType type) {
        return switch (type) {
            case COMPUTER -> "computer_specs";
            case PRINTER -> "printer_specs";
            case NETWORK -> "network_device_specs";
            case MONITOR -> "monitor_specs";
            case NONE -> null;
        };
    }

    /** Ilgili tablodaki satır (camelCase anahtarlar); yoksa boş map. */
    public Map<String, Object> find(Integer assetId, SpecType type) {
        String table = table(type);
        if (table == null) {
            return Map.of();
        }
        // ip/mac metin olarak okunur (JSON'a uygun)
        String cols = switch (type) {
            case PRINTER -> "printer_type, is_color, is_duplex, host(ip_address) AS ip_address";
            case NETWORK -> "device_type, port_count, host(ip_address) AS ip_address, "
                    + "mac_address::text AS mac_address, firmware_version";
            case COMPUTER -> "computer_kind, cpu, ram_gb, storage_gb, storage_type, os_name, os_version";
            case MONITOR -> "screen_size_inch, resolution, panel_type";
            default -> "*";
        };
        List<Map<String, Object>> rows = jdbc.query("SELECT " + cols + " FROM " + table + " WHERE asset_id = :id",
                Map.of("id", assetId), (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    ResultSetMetaData md = rs.getMetaData();
                    for (int c = 1; c <= md.getColumnCount(); c++) {
                        m.put(camel(md.getColumnLabel(c)), rs.getObject(c));
                    }
                    return m;
                });
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    public void upsert(Integer assetId, SpecType type, SpecRequest r) {
        MapSqlParameterSource p = new MapSqlParameterSource("id", assetId);
        String sql = switch (type) {
            case COMPUTER -> {
                p.addValue("kind", r.computerKind()).addValue("cpu", blank(r.cpu())).addValue("ram", r.ramGb())
                        .addValue("storage", r.storageGb()).addValue("stype", blank(r.storageType()))
                        .addValue("os", blank(r.osName())).addValue("osv", blank(r.osVersion()));
                yield """
                        INSERT INTO computer_specs (asset_id, computer_kind, cpu, ram_gb, storage_gb, storage_type, os_name, os_version)
                        VALUES (:id, :kind, :cpu, :ram, :storage, :stype, :os, :osv)
                        ON CONFLICT (asset_id) DO UPDATE SET computer_kind = EXCLUDED.computer_kind, cpu = EXCLUDED.cpu,
                          ram_gb = EXCLUDED.ram_gb, storage_gb = EXCLUDED.storage_gb, storage_type = EXCLUDED.storage_type,
                          os_name = EXCLUDED.os_name, os_version = EXCLUDED.os_version""";
            }
            case PRINTER -> {
                p.addValue("ptype", r.printerType()).addValue("color", Boolean.TRUE.equals(r.color()))
                        .addValue("duplex", Boolean.TRUE.equals(r.duplex())).addValue("ip", blank(r.ipAddress()));
                yield """
                        INSERT INTO printer_specs (asset_id, printer_type, is_color, is_duplex, ip_address)
                        VALUES (:id, :ptype, :color, :duplex, CAST(:ip AS inet))
                        ON CONFLICT (asset_id) DO UPDATE SET printer_type = EXCLUDED.printer_type,
                          is_color = EXCLUDED.is_color, is_duplex = EXCLUDED.is_duplex, ip_address = EXCLUDED.ip_address""";
            }
            case NETWORK -> {
                p.addValue("dtype", r.deviceType()).addValue("ports", r.portCount()).addValue("ip", blank(r.ipAddress()))
                        .addValue("mac", blank(r.macAddress())).addValue("fw", blank(r.firmwareVersion()));
                yield """
                        INSERT INTO network_device_specs (asset_id, device_type, port_count, ip_address, mac_address, firmware_version)
                        VALUES (:id, :dtype, :ports, CAST(:ip AS inet), CAST(:mac AS macaddr), :fw)
                        ON CONFLICT (asset_id) DO UPDATE SET device_type = EXCLUDED.device_type,
                          port_count = EXCLUDED.port_count, ip_address = EXCLUDED.ip_address,
                          mac_address = EXCLUDED.mac_address, firmware_version = EXCLUDED.firmware_version""";
            }
            case MONITOR -> {
                p.addValue("size", r.screenSizeInch()).addValue("res", blank(r.resolution()))
                        .addValue("panel", blank(r.panelType()));
                yield """
                        INSERT INTO monitor_specs (asset_id, screen_size_inch, resolution, panel_type)
                        VALUES (:id, :size, :res, :panel)
                        ON CONFLICT (asset_id) DO UPDATE SET screen_size_inch = EXCLUDED.screen_size_inch,
                          resolution = EXCLUDED.resolution, panel_type = EXCLUDED.panel_type""";
            }
            case NONE -> null;
        };
        if (sql != null) {
            jdbc.update(sql, p);
        }
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static String camel(String snake) {
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (char ch : snake.toCharArray()) {
            if (ch == '_') {
                up = true;
            } else {
                b.append(up ? Character.toUpperCase(ch) : ch);
                up = false;
            }
        }
        String s = b.toString();
        // is_color -> color, is_duplex -> duplex (istek alanlarıyla aynı ad)
        return s.startsWith("is") && s.length() > 2 && Character.isUpperCase(s.charAt(2))
                ? Character.toLowerCase(s.charAt(2)) + s.substring(3) : s;
    }
}
