package com.smartkrishi.price;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.notify.AlertService;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.price.PriceDtos.ImportResult;
import com.smartkrishi.price.PriceDtos.RowError;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.time.format.ResolverStyle;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks an uploaded price CSV and saves it.
 *
 * Rules:
 *  - ALL-OR-NOTHING: if any line has a problem, nothing is saved and every problem is listed.
 *  - A line that is already stored (same market, crop, variety, date and source) is skipped
 *    and counted as a duplicate, so uploading the same file twice is safe.
 *  - Every saved price is linked to the source the admin chose and to this upload (batch),
 *    so it can always be traced, and undone if it was a mistake.
 */
@Service
public class PriceImportService {

    public static final int MAX_ROWS = 5000;
    private static final int MAX_ERRORS_RETURNED = 100;
    private static final BigDecimal MAX_PRICE = new BigDecimal("1000000"); // Rs 10 lakh per quintal: surely a typo
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT),  // 2026-12-01 (recommended)
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT),  // 01-12-2026
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)); // 01/12/2026 (Excel)
    // STRICT: 31-02-2026 is rejected instead of quietly becoming 28-02-2026.

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final AlertService alerts;

    public PriceImportService(JdbcTemplate jdbc, AuditService audit, AlertService alerts) {
        this.alerts = alerts;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    private record ValidRow(int line, LocalDate date, long marketId, long cropId, String variety,
                            BigDecimal min, BigDecimal max, BigDecimal modal, BigDecimal arrival) {
    }

    @Transactional
    public ImportResult importCsv(String csvText, String fileName, String sourceCode, String sourceReference,
                                  Long adminId, HttpServletRequest http) {
        Long sourceId = jdbc.query("SELECT id FROM price_sources WHERE code = ?",
                rs -> rs.next() ? rs.getLong(1) : null, sourceCode);
        if (sourceId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SOURCE_UNKNOWN", "Unknown price source");
        }

        List<PriceCsvParser.Line> lines = PriceCsvParser.parse(csvText);
        if (lines.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_EMPTY", "The file is empty");
        }
        List<String> header = lines.get(0).cells().stream().map(h -> h.toLowerCase(Locale.ROOT)).toList();
        if (!header.equals(PriceCsvParser.HEADER)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "HEADER_INVALID",
                    "First line must be: " + String.join(",", PriceCsvParser.HEADER));
        }
        List<PriceCsvParser.Line> dataLines = lines.subList(1, lines.size());
        if (dataLines.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_EMPTY", "The file has no price lines");
        }
        if (dataLines.size() > MAX_ROWS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOO_MANY_ROWS", "At most " + MAX_ROWS + " lines per file");
        }

        Map<String, Long> markets = codeMap("SELECT code, id FROM markets WHERE active = TRUE");
        Map<String, Long> crops = codeMap("SELECT code, id FROM crops WHERE active = TRUE");
        LocalDate today = PriceQueryService.today();

        List<RowError> errors = new ArrayList<>();
        List<ValidRow> valid = new ArrayList<>();
        Set<String> seenInFile = new HashSet<>();

        for (PriceCsvParser.Line line : dataLines) {
            List<String> c = line.cells();
            int n = line.number();
            if (c.size() != PriceCsvParser.HEADER.size()) {
                errors.add(new RowError(n, null, "COLUMN_COUNT"));
                continue;
            }
            int before = errors.size();

            LocalDate date = parseDate(c.get(0));
            if (date == null) {
                errors.add(new RowError(n, "price_date", "DATE_INVALID"));
            } else if (date.isAfter(today)) {
                errors.add(new RowError(n, "price_date", "DATE_IN_FUTURE"));
            }
            Long marketId = markets.get(c.get(1).toUpperCase(Locale.ROOT));
            if (marketId == null) {
                errors.add(new RowError(n, "market_code", "MARKET_UNKNOWN"));
            }
            Long cropId = crops.get(c.get(2).toUpperCase(Locale.ROOT));
            if (cropId == null) {
                errors.add(new RowError(n, "crop_code", "CROP_UNKNOWN"));
            }
            String variety = c.get(3).isBlank() ? "Other" : c.get(3);
            if (variety.length() > 60) {
                errors.add(new RowError(n, "variety", "TOO_LONG"));
            }
            BigDecimal min = parsePrice(c.get(4), n, "min_price", errors);
            BigDecimal max = parsePrice(c.get(5), n, "max_price", errors);
            BigDecimal modal = parsePrice(c.get(6), n, "modal_price", errors);
            if (min != null && max != null && modal != null
                    && (min.compareTo(modal) > 0 || modal.compareTo(max) > 0)) {
                errors.add(new RowError(n, "modal_price", "PRICE_ORDER"));
            }
            BigDecimal arrival = null;
            if (!c.get(7).isBlank()) {
                arrival = parseNumber(c.get(7));
                if (arrival == null || arrival.signum() < 0) {
                    errors.add(new RowError(n, "arrival_quintal", "NUMBER_INVALID"));
                }
            }
            if (errors.size() > before) {
                continue;
            }
            String key = date + "|" + marketId + "|" + cropId + "|" + variety.toLowerCase(Locale.ROOT);
            if (!seenInFile.add(key)) {
                errors.add(new RowError(n, null, "DUPLICATE_IN_FILE"));
                continue;
            }
            valid.add(new ValidRow(n, date, marketId, cropId, variety, min, max, modal, arrival));
        }

        if (!errors.isEmpty()) {
            boolean truncated = errors.size() > MAX_ERRORS_RETURNED;
            return new ImportResult(false, null, dataLines.size(), 0, 0,
                    truncated ? errors.subList(0, MAX_ERRORS_RETURNED) : errors, truncated);
        }

        // Everything is valid: save.
        long batchId = insertBatch(sourceId, sourceReference, fileName, dataLines.size(), adminId);
        Map<String, Long> varietyIds = new HashMap<>();
        int imported = 0;
        int duplicate = 0;
        for (ValidRow r : valid) {
            long varietyId = varietyIds.computeIfAbsent(r.cropId() + "|" + r.variety().toLowerCase(Locale.ROOT),
                    k -> findOrCreateVariety(r.cropId(), r.variety()));
            Integer exists = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM daily_prices
                    WHERE market_id = ? AND crop_id = ? AND variety_id = ? AND price_date = ? AND source_id = ?
                    """, Integer.class, r.marketId(), r.cropId(), varietyId, Date.valueOf(r.date()), sourceId);
            if (exists != null && exists > 0) {
                duplicate++;
                continue;
            }
            jdbc.update("""
                    INSERT INTO daily_prices (market_id, crop_id, variety_id, price_date, min_price, max_price,
                                              modal_price, arrival_quintal, source_id, batch_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, r.marketId(), r.cropId(), varietyId, Date.valueOf(r.date()), r.min(), r.max(), r.modal(),
                    r.arrival(), sourceId, batchId);
            imported++;
        }
        jdbc.update("UPDATE price_import_batches SET rows_imported = ?, rows_duplicate = ? WHERE id = ?",
                imported, duplicate, batchId);
        audit.log(adminId, AuditService.PRICES_IMPORTED, "PRICE_BATCH", batchId,
                sourceCode + ": " + imported + " saved, " + duplicate + " duplicates, file " + fileName, http);
        if (imported > 0) {
            alerts.checkBatch(batchId);
        }
        return new ImportResult(true, batchId, dataLines.size(), imported, duplicate, List.of(), false);
    }

    /** Deletes one upload and all prices it added. */
    @Transactional
    public int undoBatch(long batchId, Long adminId, HttpServletRequest http) {
        Integer found = jdbc.queryForObject("SELECT COUNT(*) FROM price_import_batches WHERE id = ?", Integer.class,
                batchId);
        if (found == null || found == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BATCH_NOT_FOUND", "Upload not found");
        }
        int deleted = jdbc.update("DELETE FROM daily_prices WHERE batch_id = ?", batchId);
        jdbc.update("DELETE FROM price_import_batches WHERE id = ?", batchId);
        audit.log(adminId, AuditService.PRICE_IMPORT_UNDONE, "PRICE_BATCH", batchId, deleted + " prices removed", http);
        return deleted;
    }

    // ---------- helpers ----------

    private Map<String, Long> codeMap(String sql) {
        Map<String, Long> map = new HashMap<>();
        jdbc.query(sql, rs -> {
            map.put(rs.getString(1).toUpperCase(Locale.ROOT), rs.getLong(2));
        });
        return map;
    }

    private long insertBatch(long sourceId, String reference, String fileName, int total, Long adminId) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO price_import_batches (source_id, source_reference, file_name, rows_total,
                                                      rows_imported, rows_duplicate, uploaded_by)
                    VALUES (?, ?, ?, ?, 0, 0, ?)
                    """, new String[] {"id"});
            ps.setLong(1, sourceId);
            ps.setString(2, reference);
            ps.setString(3, fileName);
            ps.setInt(4, total);
            ps.setObject(5, adminId); // null for automatic imports (no admin behind them)
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private long findOrCreateVariety(long cropId, String name) {
        Long id = jdbc.query("SELECT id FROM crop_varieties WHERE crop_id = ? AND LOWER(name) = LOWER(?)",
                rs -> rs.next() ? rs.getLong(1) : null, cropId, name);
        if (id != null) {
            return id;
        }
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO crop_varieties (crop_id, name) VALUES (?, ?)",
                    new String[] {"id"});
            ps.setLong(1, cropId);
            ps.setString(2, name);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    static LocalDate parseDate(String value) {
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                return LocalDate.parse(value.trim(), f);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        return null;
    }

    /** Accepts "2500", "2500.50" and "2,500" (Excel thousands separator). */
    static BigDecimal parseNumber(String value) {
        String cleaned = value.replace(",", "").replace(" ", "");
        if (!cleaned.matches("\\d+(\\.\\d{1,2})?")) {
            return null;
        }
        return new BigDecimal(cleaned);
    }

    private static BigDecimal parsePrice(String value, int line, String column, List<RowError> errors) {
        BigDecimal p = parseNumber(value);
        if (p == null || p.signum() <= 0 || p.compareTo(MAX_PRICE) >= 0) {
            errors.add(new RowError(line, column, "PRICE_INVALID"));
            return null;
        }
        return p;
    }
}
