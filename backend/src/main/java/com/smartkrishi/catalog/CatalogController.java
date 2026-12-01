package com.smartkrishi.catalog;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reference lists used by the price screens and the CSV upload.
 * GET /api/crops                 all active crops
 * GET /api/markets?districtId=   all active APMC markets (optionally in one district)
 *
 * Phase 3 uses plain SQL (JdbcTemplate) for prices and lists: the queries are reports
 * and bulk imports, which are easier to read and faster as SQL than as JPA entities.
 */
@RestController
@RequestMapping("/api")
public class CatalogController {

    public record CropDto(Long id, String code, String nameEn, String nameKn, String category, String unit) {
    }

    public record MarketDto(Long id, String code, String nameEn, String nameKn, String marketType,
                            Long districtId, String districtNameEn, String districtNameKn) {
    }

    private final JdbcTemplate jdbc;

    public CatalogController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/crops")
    public List<CropDto> crops() {
        return jdbc.query("""
                SELECT id, code, name_en, name_kn, category, unit FROM crops
                WHERE active = TRUE ORDER BY name_en
                """, (rs, i) -> new CropDto(rs.getLong("id"), rs.getString("code"), rs.getString("name_en"),
                rs.getString("name_kn"), rs.getString("category"), rs.getString("unit")));
    }

    @GetMapping("/markets")
    public List<MarketDto> markets(@RequestParam(required = false) Long districtId) {
        String sql = """
                SELECT m.id, m.code, m.name_en, m.name_kn, m.market_type, d.id AS district_id,
                       d.name_en AS district_en, d.name_kn AS district_kn
                FROM markets m JOIN districts d ON d.id = m.district_id
                WHERE m.active = TRUE
                """ + (districtId == null ? "" : " AND m.district_id = ?") + " ORDER BY m.name_en";
        Object[] args = districtId == null ? new Object[0] : new Object[] {districtId};
        return jdbc.query(sql, (rs, i) -> new MarketDto(rs.getLong("id"), rs.getString("code"), rs.getString("name_en"),
                rs.getString("name_kn"), rs.getString("market_type"), rs.getLong("district_id"),
                rs.getString("district_en"), rs.getString("district_kn")), args);
    }
}
