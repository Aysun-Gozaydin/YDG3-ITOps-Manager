package com.itops.manager.repository.query;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itops.manager.dto.NotificationDtos.AuditItem;
import com.itops.manager.dto.NotificationDtos.NotificationItem;
import com.itops.manager.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Map;

/**
 * Bildirimler (kullanıcıya özel) ve denetim kayıtları (salt okunur).
 * Okundu işaretleme yalnızca alıcının kendi satırında çalışır (WHERE recipient_id = :user).
 * Bildirim üretimi: fn_generate_due_notifications (idempotent, dedup_key).
 */
@Repository
public class NotificationQueryRepository {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    public NotificationQueryRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    private static final String N_FROM = """
              FROM notifications n LEFT JOIN assets a ON a.asset_id = n.asset_id
             WHERE n.recipient_id = :user
               AND (CAST(:unread AS boolean) IS NULL OR n.is_read = NOT :unread)
               AND (CAST(:severity AS varchar) IS NULL OR n.severity = :severity)
               AND (CAST(:type AS varchar) IS NULL OR n.notification_type = :type)
            """;

    public PageResponse<NotificationItem> list(Integer userId, Boolean unread, String severity, String type, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("user", userId).addValue("unread", unread)
                .addValue("severity", severity).addValue("type", type);
        return SqlPaging.page(jdbc, "SELECT n.*, a.asset_tag" + N_FROM, "SELECT count(*)" + N_FROM, p, pageable,
                Map.of("createdAt", "n.created_at", "severity", "n.severity"), "n.created_at DESC, n.notification_id DESC",
                (rs, i) -> new NotificationItem(rs.getLong("notification_id"), rs.getString("notification_type"),
                        rs.getString("severity"), rs.getString("title"), rs.getString("message"),
                        Rows.integer(rs, "asset_id"), rs.getString("asset_tag"), Rows.integer(rs, "ticket_id"),
                        Rows.integer(rs, "maintenance_id"), rs.getBoolean("is_read"), Rows.time(rs, "read_at"),
                        Rows.time(rs, "created_at")));
    }

    public long unreadCount(Integer userId) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = :u AND NOT is_read",
                Map.of("u", userId), Long.class);
    }

    /** 1 = işaretlendi, 0 = bulunamadı / başkasının / zaten okunmuş. */
    public int markRead(Long id, Integer userId) {
        return jdbc.update("UPDATE notifications SET is_read = true, read_at = now() "
                + "WHERE notification_id = :id AND recipient_id = :u AND NOT is_read", Map.of("id", id, "u", userId));
    }

    public boolean belongsTo(Long id, Integer userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM notifications "
                + "WHERE notification_id = :id AND recipient_id = :u)", Map.of("id", id, "u", userId), Boolean.class));
    }

    public int markAllRead(Integer userId) {
        return jdbc.update("UPDATE notifications SET is_read = true, read_at = now() WHERE recipient_id = :u AND NOT is_read",
                Map.of("u", userId));
    }

    /** fn_generate_due_notifications: garanti 60/30 gün, yaklaşan ve geciken bakım. Uretilen yeni bildirim sayısı. */
    public int generateDue() {
        Integer n = jdbc.queryForObject("SELECT fn_generate_due_notifications()", Map.of(), Integer.class);
        return n == null ? 0 : n;
    }

    // ------------------------------------------------------------------ denetim kayıtları

    private static final String A_FROM = """
              FROM audit_logs l
              LEFT JOIN users u ON u.user_id = l.actor_user_id
              LEFT JOIN employees e ON e.employee_id = u.employee_id
             WHERE (CAST(:actor AS integer) IS NULL OR l.actor_user_id = :actor)
               AND (CAST(:action AS varchar) IS NULL OR l.action = :action)
               AND (CAST(:entity AS varchar) IS NULL OR l.entity_type = :entity)
               AND (CAST(:entityId AS bigint) IS NULL OR l.entity_id = :entityId)
               AND (CAST(:from AS date) IS NULL OR l.created_at >= CAST(:from AS date))
               AND (CAST(:to AS date) IS NULL OR l.created_at < CAST(:to AS date) + 1)
            """;

    public PageResponse<AuditItem> audit(Integer actor, String action, String entity, Long entityId, LocalDate from,
                                         LocalDate to, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("actor", actor).addValue("action", action)
                .addValue("entity", entity).addValue("entityId", entityId).addValue("from", from).addValue("to", to);
        return SqlPaging.page(jdbc, "SELECT l.*, e.first_name || ' ' || e.last_name AS actor_name, "
                        + "l.old_values::text AS old_json, l.new_values::text AS new_json" + A_FROM,
                "SELECT count(*)" + A_FROM, p, pageable, Map.of("createdAt", "l.created_at"),
                "l.created_at DESC, l.audit_id DESC",
                (rs, i) -> new AuditItem(rs.getLong("audit_id"), Rows.integer(rs, "actor_user_id"), rs.getString("actor_name"),
                        rs.getString("action"), rs.getString("entity_type"), Rows.longValue(rs, "entity_id"),
                        parse(rs.getString("old_json")), parse(rs.getString("new_json")), Rows.time(rs, "created_at")));
    }

    public java.util.List<String> auditEntityTypes() {
        return jdbc.queryForList("SELECT DISTINCT entity_type FROM audit_logs ORDER BY 1", Map.of(), String.class);
    }

    private Map<String, Object> parse(String s) {
        if (s == null) {
            return null;
        }
        try {
            return json.readValue(s, MAP);
        } catch (Exception e) {
            return Map.of("raw", s);
        }
    }
}
