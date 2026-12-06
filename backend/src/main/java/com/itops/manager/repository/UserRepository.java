package com.itops.manager.repository;

import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** users tablosu için Spring Data JPA deposu (giriş için e-postaya göre arama dahil). */
public interface UserRepository extends JpaRepository<User, Integer> {

    /** Giriş adı employees.email'dir. E-posta çağırmadan önce küçük harfe çevrilmiş olmalıdır. */
    @Query("select u from User u join fetch u.employee e where e.email = :email")
    Optional<User> findByEmailWithEmployee(@Param("email") String email);

    @Query("select u from User u join fetch u.employee where u.userId = :userId")
    Optional<User> findByIdWithEmployee(@Param("userId") Integer userId);

    @Query("select u from User u join fetch u.employee e order by e.lastName, e.firstName, u.userId")
    List<User> findAllWithEmployee();

    boolean existsByEmployee_EmployeeId(Integer employeeId);

    Optional<User> findByEmployee_EmployeeId(Integer employeeId);

    /** Satır bazlı görünürlük için: kullanıcının bağlı olduğu çalışan. */
    @Query("select u.employee.employeeId from User u where u.userId = :userId")
    Optional<Integer> findEmployeeIdByUserId(@Param("userId") Integer userId);

    /**
     * Aktif ADMIN satırlarını kilitler (SELECT ... FOR UPDATE). Iki Admin aynı anda birbirini
     * pasifleştirmeye çalışırsa ikinci işlem birincinin bitmesini bekler; böylece "son aktif ADMIN"
     * kontrolü yarış durumunda da doğru kalır.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u join u.employee e "
            + "where u.role = :role and u.accountStatus = :status and e.active = true")
    List<User> lockUsersByRoleAndStatus(@Param("role") UserRole role, @Param("status") AccountStatus status);
}
