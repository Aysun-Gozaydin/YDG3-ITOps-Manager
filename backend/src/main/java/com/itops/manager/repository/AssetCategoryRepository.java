package com.itops.manager.repository;

import com.itops.manager.entity.AssetCategory;
import org.springframework.data.jpa.repository.JpaRepository;

/** asset_categories tablosu için Spring Data JPA deposu (temel CRUD + ada göre sorgular). */
public interface AssetCategoryRepository extends JpaRepository<AssetCategory, Integer> {

    boolean existsByName(String name);

    boolean existsByNameAndCategoryIdNot(String name, Integer categoryId);
}
