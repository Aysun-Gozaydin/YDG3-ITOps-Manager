package com.itops.manager.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Faz 1: teknik özellik, konum geçmişi, tedarikçi/satın alma, kategori, sayfalı liste. */
class InventoryIntegrationTest extends IntegrationTestBase {

    @Test
    void createWithComputerSpecsAndUpdateSpecs() throws Exception {
        String req = "{\"assetTag\":\"INV-1\",\"categoryId\":" + categoryId + ",\"brand\":\"Lenovo\",\"model\":\"T14\","
                + "\"specs\":{\"computerKind\":\"LAPTOP\",\"cpu\":\"i7\",\"ramGb\":16,\"storageType\":\"NVME\"}}";
        JsonNode created = read(as(it, post("/api/v1/assets"), req).andExpect(status().isCreated())
                .andExpect(jsonPath("$.specs.computerKind").value("LAPTOP"))
                .andExpect(jsonPath("$.specs.ramGb").value(16)));
        int id = created.get("assetId").asInt();

        as(it, put("/api/v1/assets/" + id + "/specs"), "{\"computerKind\":\"DESKTOP\",\"ramGb\":32}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.specs.computerKind").value("DESKTOP"))
                .andExpect(jsonPath("$.specs.cpu").value(nullValue()));
        // tür zorunlu, yanlış enum 400
        as(it, put("/api/v1/assets/" + id + "/specs"), "{\"ramGb\":8}").andExpect(status().isBadRequest());
        as(it, put("/api/v1/assets/" + id + "/specs"), "{\"computerKind\":\"TABLET\"}").andExpect(status().isBadRequest());
        assertThat(auditCount("computer_specs", "UPDATE")).isEqualTo(1);
    }

    @Test
    void printerSpecsStoreInetAndRejectWrongType() throws Exception {
        int cat = jdbc.queryForObject("INSERT INTO asset_categories (name, spec_type) VALUES ('INV Yazıcı','PRINTER') "
                + "RETURNING category_id", Integer.class);
        int id = read(as(admin, post("/api/v1/assets"), "{\"assetTag\":\"INV-P\",\"categoryId\":" + cat
                + ",\"brand\":\"HP\",\"model\":\"M404\",\"specs\":{\"printerType\":\"LASER\",\"ipAddress\":\"10.0.0.5\",\"duplex\":true}}")
                .andExpect(status().isCreated())).get("assetId").asInt();
        as(admin, get("/api/v1/assets/" + id)).andExpect(jsonPath("$.specs.ipAddress").value("10.0.0.5"))
                .andExpect(jsonPath("$.specs.duplex").value(true));
        as(admin, put("/api/v1/assets/" + id + "/specs"), "{\"printerType\":\"LASER\",\"ipAddress\":\"999.1.1.1\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void locationHistoryOnlyAdminAndPreviousIsClosed() throws Exception {
        int id = newAsset("INV-L");
        String loc1 = "{\"building\":\"A Blok\",\"floor\":\"2\",\"room\":\"201\"}";
        String loc2 = "{\"building\":\"B Blok\",\"floor\":\"Zemin\",\"room\":\"Depo\",\"note\":\"Taşındı\"}";
        as(it, post("/api/v1/assets/" + id + "/locations"), loc1).andExpect(status().isForbidden());
        as(userA, post("/api/v1/assets/" + id + "/locations"), loc1).andExpect(status().isForbidden());

        as(admin, post("/api/v1/assets/" + id + "/locations"), loc1).andExpect(status().isCreated());
        as(admin, post("/api/v1/assets/" + id + "/locations"), loc2).andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].building").value("B Blok"))
                .andExpect(jsonPath("$[0].validTo").value(nullValue()))
                .andExpect(jsonPath("$[1].validTo").isNotEmpty());   // önceki konum trigger ile kapandı
        as(it, get("/api/v1/assets/" + id)).andExpect(jsonPath("$.currentLocation.room").value("Depo"));
        as(it, get("/api/v1/assets?q=INV-L")).andExpect(jsonPath("$.content[0].location").value("B Blok / Zemin / Depo"));
        assertThat(auditCount("asset_location_history", "UPDATE")).isEqualTo(2);
        as(admin, post("/api/v1/assets/" + id + "/locations"), "{\"building\":\" \"}").andExpect(status().isBadRequest());
    }

    @Test
    void supplierPurchaseAndAssetLink() throws Exception {
        int sup = read(as(admin, post("/api/v1/suppliers"), "{\"name\":\"INV Tedarik A.Ş.\",\"email\":\"Satis@Tedarik.com\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.email").value("satis@tedarik.com")))
                .get("supplierId").asInt();
        as(admin, post("/api/v1/suppliers"), "{\"name\":\"INV Tedarik A.Ş.\"}").andExpect(status().isConflict());
        as(it, post("/api/v1/suppliers"), "{\"name\":\"IT ekleyemez\"}").andExpect(status().isForbidden());
        as(userA, get("/api/v1/suppliers")).andExpect(status().isForbidden());

        String preq = "{\"supplierId\":" + sup + ",\"invoiceNumber\":\"FTR-2026-1\",\"purchaseDate\":\"2026-01-10\"}";
        int pur = read(as(admin, post("/api/v1/purchases"), preq).andExpect(status().isCreated()))
                .get("purchase").get("purchaseId").asInt();
        as(admin, post("/api/v1/purchases"), preq).andExpect(status().isConflict());

        int id = read(as(it, post("/api/v1/assets"), "{\"assetTag\":\"INV-S\",\"categoryId\":" + categoryId
                + ",\"purchaseId\":" + pur + ",\"brand\":\"Dell\",\"model\":\"X\",\"purchasePrice\":1000}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.supplierName").value("INV Tedarik A.Ş.")))
                .get("assetId").asInt();
        as(it, get("/api/v1/purchases/" + pur)).andExpect(status().isOk())
                .andExpect(jsonPath("$.purchase.assetCount").value(1))
                .andExpect(jsonPath("$.purchase.totalAmount").value(1000.0))
                .andExpect(jsonPath("$.assets[0].assetId").value(id));
        as(it, post("/api/v1/assets"), "{\"assetTag\":\"INV-S2\",\"categoryId\":" + categoryId
                + ",\"purchaseId\":999999,\"brand\":\"Dell\",\"model\":\"X\"}").andExpect(status().isBadRequest());
    }

    @Test
    void categorySpecTypeLockedWhenAssetsExist() throws Exception {
        int cat = read(as(it, post("/api/v1/asset-categories"), "{\"name\":\"INV Tablet\",\"specType\":\"NONE\"}")
                .andExpect(status().isCreated())).get("categoryId").asInt();
        as(it, post("/api/v1/asset-categories"), "{\"name\":\"INV Tablet\",\"specType\":\"NONE\"}").andExpect(status().isConflict());
        as(it, put("/api/v1/asset-categories/" + categoryId), "{\"name\":\"Yeni Ad\",\"specType\":\"MONITOR\"}")
                .andExpect(status().isOk());   // kategoride henüz cihaz yok
        newAssetIn(cat);
        as(it, put("/api/v1/asset-categories/" + cat), "{\"name\":\"INV Tablet\",\"specType\":\"COMPUTER\"}")
                .andExpect(status().isConflict());
        as(userA, get("/api/v1/asset-categories")).andExpect(status().isOk());
    }

    private void newAssetIn(int cat) throws Exception {
        as(admin, post("/api/v1/assets"), "{\"assetTag\":\"INV-T\",\"categoryId\":" + cat + ",\"brand\":\"A\",\"model\":\"B\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void pagedSearchAndSortWhitelist() throws Exception {
        for (int i = 1; i <= 3; i++) {
            newAsset("PG-" + i);
        }
        as(it, get("/api/v1/assets?q=pg-&size=2&sort=assetTag,desc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].assetTag").value("PG-3"));
        // beyaz listede olmayan sıralama alanı yok sayılır (SQL'e girmez)
        as(it, get("/api/v1/assets?q=pg-&sort=asset_tag;drop table assets,asc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].assetTag").value("PG-1"));
    }
}
