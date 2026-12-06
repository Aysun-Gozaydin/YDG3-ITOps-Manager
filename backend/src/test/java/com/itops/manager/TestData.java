package com.itops.manager;

import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.Employee;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import org.springframework.test.util.ReflectionTestUtils;

/** Birim testleri için bellek-içi Employee/User nesneleri (veritabanı yok). */
public final class TestData {

    private TestData() {
    }

    public static Employee employee(int id, String email, boolean active) {
        Employee e = new Employee();
        ReflectionTestUtils.setField(e, "employeeId", id);
        e.setEmail(email);
        e.setFirstName("Ad" + id);
        e.setLastName("Soyad" + id);
        e.setActive(active);
        return e;
    }

    public static User user(int id, UserRole role, AccountStatus status, String passwordHash) {
        User u = new User();
        u.setUserId(id);
        u.setEmployee(employee(100 + id, "user" + id + "@itops.local", true));
        u.setRole(role);
        u.setAccountStatus(status);
        u.setPasswordHash(passwordHash);
        return u;
    }
}
