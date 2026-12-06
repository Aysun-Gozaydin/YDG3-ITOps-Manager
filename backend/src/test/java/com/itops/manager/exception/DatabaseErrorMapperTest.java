package com.itops.manager.exception;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mesaj biçimleri PostgreSQL sürücüsünün gerçek mesajlarından alınmıştır.
 * Gerçek veritabanı hatasıyla doğrulama: EmployeeDepartmentIntegrationTest.
 */
class DatabaseErrorMapperTest {

    private static ApiException map(String driverMessage) {
        return DatabaseErrorMapper.map(new DataIntegrityViolationException("could not execute statement",
                new SQLException(driverMessage, "23505")));
    }

    @Test
    void mapsKnownConstraintsAndTriggers() {
        ApiException ex = map("ERROR: duplicate key value violates unique constraint \"uq_employees_email\"\n"
                + "  Detail: Key (email)=(a@b.c) already exists.");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getMessage()).contains("e-posta");

        ex = map("ERROR: Çalışan 7 pasife alınamaz: iade edilmemiş zimmetli cihazı var\n"
                + "  Where: PL/pgSQL function fn_employees_deactivate() line 4 at RAISE");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getMessage()).contains("Zimmetli cihazı olan çalışan");

        ex = map("ERROR: new row for relation \"employees\" violates check constraint \"ck_employees_email_lowercase\"");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(map("violates unique constraint \"uq_departments_name\"").getMessage()).contains("departman");
    }

    @Test
    void unknownViolationGetsGenericMessageWithoutLeakingDatabaseText() {
        // Taninmayan kısıt: SQLState'e göre genel Turkce mesaj (23505 -> tekillik), DB metni sızdırılmaz.
        ApiException ex = map("ERROR: violates check constraint \"ck_some_secret_internal\"");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getMessage()).isEqualTo("Bu kayıt zaten var (tekillik kuralı)").doesNotContain("ck_");
        // SQLState'i de bilinmeyen ihlal: en genel mesaj.
        ApiException generic = DatabaseErrorMapper.map(new DataIntegrityViolationException("x",
                new SQLException("ERROR: ck_secret", "XX999")));
        assertThat(generic.getMessage()).isEqualTo(DatabaseErrorMapper.GENERIC_MESSAGE).doesNotContain("ck_");
    }
}
