package com.itops.manager.repository;

import com.itops.manager.entity.Asset;
import com.itops.manager.entity.AssetStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** assets tablosu için Spring Data JPA deposu. Tekillik ve "zimmetli mi" gibi kontroller için türetilmiş sorgular içerir. */
public interface AssetRepository extends JpaRepository<Asset, Integer> {

    /** Filtreler isteğe bağlıdır (null = filtre yok). Kategori ve departman tek sorguda gelir (N+1 yok). */
    @Query("select a from Asset a join fetch a.category c left join fetch a.department d "
            + "where (:status is null or a.status = :status) "
            + "and (:categoryId is null or c.categoryId = :categoryId) "
            + "and (:departmentId is null or d.departmentId = :departmentId) "
            + "order by a.assetTag")
    List<Asset> search(@Param("status") AssetStatus status, @Param("categoryId") Integer categoryId,
                       @Param("departmentId") Integer departmentId);

    @Query("select a from Asset a join fetch a.category left join fetch a.department where a.assetId = :assetId")
    Optional<Asset> findByIdWithDetails(@Param("assetId") Integer assetId);

    boolean existsByAssetTag(String assetTag);

    boolean existsByAssetTagAndAssetIdNot(String assetTag, Integer assetId);

    boolean existsBySerialNumber(String serialNumber);

    boolean existsBySerialNumberAndAssetIdNot(String serialNumber, Integer assetId);

    /*
     * Zimmet yazımı DB fonksiyonlarıyla yapılır (AssignmentQueryRepository); buradaki küçük kontroller native.
     * Kurallarin asıl bekçisi DB'dir (uq_assignments_active_asset, fn_check_asset_consistency).
     */

    /** Cihazın iade edilmemiş zimmeti var mi? */
    @Query(value = "select exists (select 1 from assignments where asset_id = :assetId and returned_at is null)",
            nativeQuery = true)
    boolean hasActiveAssignment(@Param("assetId") Integer assetId);

    /** Cihaz şu an bu çalışana zimmetli mi? (EMPLOYEE satır bazlı görünürlüğü.) */
    @Query(value = "select exists (select 1 from assignments where asset_id = :assetId "
            + "and employee_id = :employeeId and returned_at is null)", nativeQuery = true)
    boolean isActivelyAssignedTo(@Param("assetId") Integer assetId, @Param("employeeId") Integer employeeId);

    /** Cihazın DB'deki güncel durumu (trigger'larin yazdığı değer; JPA önbelleği kullanılmaz). */
    @Query(value = "select status from assets where asset_id = :assetId", nativeQuery = true)
    String findStatusText(@Param("assetId") Integer assetId);

    default AssetStatus findStatus(Integer assetId) {
        String s = findStatusText(assetId);
        return s == null ? null : AssetStatus.valueOf(s);
    }

    /** Çalışana şu an zimmetli cihazlar. */
    @Query("select a from Asset a join fetch a.category left join fetch a.department "
            + "where a.assetId in (:ids) order by a.assetTag")
    List<Asset> findAllWithDetailsByIdIn(@Param("ids") List<Integer> ids);

    @Query(value = "select asset_id from assignments where employee_id = :employeeId and returned_at is null",
            nativeQuery = true)
    List<Integer> findActivelyAssignedAssetIds(@Param("employeeId") Integer employeeId);
}
