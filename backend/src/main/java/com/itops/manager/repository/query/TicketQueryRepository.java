package com.itops.manager.repository.query;

import com.itops.manager.dto.PageResponse;
import com.itops.manager.dto.TicketDtos.CommentItem;
import com.itops.manager.dto.TicketDtos.HistoryItem;
import com.itops.manager.dto.TicketDtos.TicketItem;
import com.itops.manager.dto.TicketDtos.WorkloadItem;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Destek talebi okuma sorguları (JOIN), yorumlar, durum geçmişi, v_it_staff_workload, fn_ticket_resolution_time. */
@Repository
public class TicketQueryRepository {

    private static final String SELECT = """
            SELECT t.ticket_id, t.title, t.ticket_type, t.category, t.priority, t.status,
                   t.requester_id, r.first_name || ' ' || r.last_name AS requester_name, rd.name AS requester_department,
                   t.assigned_to_id, s.first_name || ' ' || s.last_name AS assignee_name,
                   t.asset_id, a.asset_tag, t.created_at, t.updated_at, t.resolved_at,
                   (EXTRACT(EPOCH FROM (COALESCE(t.resolved_at, now()) - t.created_at)) / 3600)::bigint AS age_hours
            """;
    private static final String FROM = """
              FROM support_tickets t
              JOIN employees r ON r.employee_id = t.requester_id
              JOIN departments rd ON rd.department_id = r.department_id
              LEFT JOIN employees s ON s.employee_id = t.assigned_to_id
              LEFT JOIN assets a ON a.asset_id = t.asset_id
            """;
    // open=true: kapanmamış talepler (v_open_tickets ile aynı küme: OPEN/IN_PROGRESS/WAITING)
    private static final String WHERE = """
             WHERE (CAST(:status AS varchar) IS NULL OR t.status = :status)
               AND (CAST(:open AS boolean) IS NULL OR (t.status IN ('OPEN','IN_PROGRESS','WAITING')) = :open)
               AND (CAST(:priority AS varchar) IS NULL OR t.priority = :priority)
               AND (CAST(:category AS varchar) IS NULL OR t.category = :category)
               AND (CAST(:assignee AS integer) IS NULL OR t.assigned_to_id = :assignee)
               AND (CAST(:unassigned AS boolean) IS NULL OR (t.assigned_to_id IS NULL) = :unassigned)
               AND (CAST(:requester AS integer) IS NULL OR t.requester_id = :requester)
               AND (CAST(:assetId AS integer) IS NULL OR t.asset_id = :assetId)
               AND (CAST(:q AS varchar) IS NULL OR t.title ILIKE :q OR CAST(t.ticket_id AS text) = :qraw
                    OR (r.first_name || ' ' || r.last_name) ILIKE :q OR a.asset_tag ILIKE :q)
            """;
    private static final Map<String, String> SORT = Map.of(
            "ticketId", "t.ticket_id", "createdAt", "t.created_at", "updatedAt", "t.updated_at", "status", "t.status",
            "priority", "CASE t.priority WHEN 'CRITICAL' THEN 4 WHEN 'HIGH' THEN 3 WHEN 'MEDIUM' THEN 2 ELSE 1 END",
            "title", "t.title");

    private final NamedParameterJdbcTemplate jdbc;

    public TicketQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Filter(String status, Boolean open, String priority, String category, Integer assigneeId,
                         Boolean unassigned, Integer requesterId, Integer assetId, String q) {
    }

    public PageResponse<TicketItem> search(Filter f, Pageable pageable) {
        MapSqlParameterSource p = new MapSqlParameterSource("status", f.status()).addValue("open", f.open())
                .addValue("priority", f.priority()).addValue("category", f.category())
                .addValue("assignee", f.assigneeId()).addValue("unassigned", f.unassigned())
                .addValue("requester", f.requesterId()).addValue("assetId", f.assetId())
                .addValue("q", SqlPaging.like(f.q())).addValue("qraw", f.q() == null ? null : f.q().trim().replace("#", ""));
        // Varsayılan sıralama v_open_tickets ile aynı: öncelik, sonra eskiden yeniye.
        return SqlPaging.page(jdbc, SELECT + FROM + WHERE, "SELECT count(*)" + FROM + WHERE, p, pageable, SORT,
                "CASE t.status WHEN 'OPEN' THEN 1 WHEN 'IN_PROGRESS' THEN 2 WHEN 'WAITING' THEN 3 ELSE 4 END, "
                        + "CASE t.priority WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'MEDIUM' THEN 3 ELSE 4 END, "
                        + "t.created_at DESC", TicketQueryRepository::item);
    }

    public Optional<TicketItem> find(Integer ticketId) {
        return jdbc.query(SELECT + FROM + " WHERE t.ticket_id = :id", Map.of("id", ticketId), TicketQueryRepository::item)
                .stream().findFirst();
    }

    public List<CommentItem> comments(Integer ticketId) {
        return jdbc.query("""
                SELECT c.comment_id, c.author_id, e.first_name || ' ' || e.last_name AS author_name, u.role, c.body, c.created_at
                  FROM ticket_comments c
                  JOIN employees e ON e.employee_id = c.author_id
                  LEFT JOIN users u ON u.employee_id = c.author_id
                 WHERE c.ticket_id = :id ORDER BY c.created_at, c.comment_id
                """, Map.of("id", ticketId), (rs, i) -> new CommentItem(rs.getLong("comment_id"), rs.getInt("author_id"),
                rs.getString("author_name"), rs.getString("role"), rs.getString("body"), Rows.time(rs, "created_at")));
    }

    public List<HistoryItem> history(Integer ticketId) {
        return jdbc.query("""
                SELECT h.history_id, h.old_status, h.new_status, h.changed_by_id,
                       e.first_name || ' ' || e.last_name AS changed_by_name, h.changed_at
                  FROM ticket_status_history h JOIN employees e ON e.employee_id = h.changed_by_id
                 WHERE h.ticket_id = :id ORDER BY h.changed_at, h.history_id
                """, Map.of("id", ticketId), (rs, i) -> new HistoryItem(rs.getLong("history_id"), rs.getString("old_status"),
                rs.getString("new_status"), rs.getInt("changed_by_id"), rs.getString("changed_by_name"),
                Rows.time(rs, "changed_at")));
    }

    /** fn_ticket_resolution_time: çözülmemiş talepte NULL. Dakika olarak döner. */
    public Long resolutionMinutes(Integer ticketId) {
        return jdbc.queryForObject("SELECT (EXTRACT(EPOCH FROM fn_ticket_resolution_time(:id)) / 60)::bigint",
                Map.of("id", ticketId), Long.class);
    }

    /** v_it_staff_workload: aktif IT_STAFF ve is yukleri (atama listesi). */
    public List<WorkloadItem> workload() {
        return jdbc.query("SELECT * FROM v_it_staff_workload ORDER BY active_tickets, staff_name",
                (rs, i) -> new WorkloadItem(rs.getInt("employee_id"), rs.getString("staff_name"),
                        rs.getLong("active_tickets"), rs.getLong("high_priority_tickets"), rs.getLong("open_maintenance")));
    }

    private static TicketItem item(ResultSet rs, int i) throws SQLException {
        return new TicketItem(rs.getInt("ticket_id"), rs.getString("title"), rs.getString("ticket_type"),
                rs.getString("category"), rs.getString("priority"), rs.getString("status"), rs.getInt("requester_id"),
                rs.getString("requester_name"), rs.getString("requester_department"), Rows.integer(rs, "assigned_to_id"),
                rs.getString("assignee_name"), Rows.integer(rs, "asset_id"), rs.getString("asset_tag"),
                Rows.time(rs, "created_at"), Rows.time(rs, "updated_at"), Rows.time(rs, "resolved_at"),
                Rows.longValue(rs, "age_hours"));
    }
}
