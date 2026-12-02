package com.smartkrishi.pricefeed;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.price.PriceImportService;
import com.smartkrishi.price.PriceQueryService;
import com.smartkrishi.price.PriceDtos.ImportResult;
import com.smartkrishi.pricefeed.DataGovInClient.FeedException;
import com.smartkrishi.pricefeed.DataGovInClient.FeedRecord;
import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

/**
 * Automatic daily prices: fetch from data.gov.in, keep Karnataka rows, match market and crop
 * names to this app, drop rows that would fail the normal checks, and save the rest through the
 * SAME importer the admin's CSV upload uses (same checks, duplicates skipped, price alerts fire,
 * the upload can be undone from the Price uploads page).
 */
@Service
public class PriceFeedService {

    public static final String SOURCE_CODE = "OGD_DATAGOVIN";
    private static final Logger log = LoggerFactory.getLogger(PriceFeedService.class);
    private static final BigDecimal MAX_PRICE = new BigDecimal("1000000");
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT));

    public record Run(long id, Instant startedAt, Instant finishedAt, String trigger, String triggeredByName,
                      String status, int recordsReceived, int recordsState, int rowsMatched, int rowsImported,
                      int rowsDuplicate, int rowsUnmatched, int rowsIgnored, int rowsInvalid, Long batchId,
                      String message) {
    }

    public record Unmatched(long id, String kind, String externalName, String district, int seenCount,
                            Instant lastSeenAt) {
    }

    public record Alias(long id, String kind, String externalName, Long marketId, String marketName, Long cropId,
                        String cropName, boolean ignored, boolean builtIn, Instant createdAt) {
    }

    public record Status(boolean keyConfigured, String schedule, String zone, Instant nextRunAt, String state,
                         String resourceId, boolean running, List<Run> runs, List<Unmatched> unmatched,
                         List<Alias> aliases) {
    }

    public record AliasRequest(String kind, String externalName, Long targetId, Boolean ignore) {
    }

    private record Row(LocalDate date, String marketCode, String cropCode, String variety, BigDecimal min,
                       BigDecimal max, BigDecimal modal) {
    }

    private final DataGovInProperties props;
    private final DataGovInClient client;
    private final PriceImportService importer;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public PriceFeedService(DataGovInProperties props, DataGovInClient client, PriceImportService importer,
                            AuditService audit, JdbcTemplate jdbc) {
        this.props = props;
        this.client = client;
        this.importer = importer;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ running

    /** Called by the daily schedule. Does nothing when no API key is set. */
    public void runAutomatic() {
        if (!props.keyConfigured()) {
            log.debug("Daily price import skipped: DATA_GOV_IN_API_KEY is not set");
            return;
        }
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            doRun("AUTO", null);
        } finally {
            running.set(false);
        }
    }

    /** "Import now" button. */
    public Run runNow(long adminId) {
        if (!props.keyConfigured()) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_API_KEY",
                    "Put your data.gov.in API key in .env (DATA_GOV_IN_API_KEY) and restart the backend");
        }
        if (!running.compareAndSet(false, true)) {
            throw new ApiException(HttpStatus.CONFLICT, "FEED_BUSY", "An import is already running");
        }
        try {
            return doRun("MANUAL", adminId);
        } finally {
            running.set(false);
        }
    }

    private Run doRun(String trigger, Long adminId) {
        long runId = startRun(trigger, adminId);
        int[] c = new int[8]; // received, state, matched, imported, duplicate, unmatched, ignored, invalid
        Long batchId = null;
        String status;
        String message;
        try {
            DataGovInClient.FeedResult feed = client.fetchState();
            c[0] = feed.received();
            String wantedState = NameMatcher.normalize(props.state());
            List<FeedRecord> inState = feed.records().stream()
                    .filter(r -> NameMatcher.normalize(r.state()).equals(wantedState)).toList();
            c[1] = inState.size();

            Map<String, Long> marketAliases = aliases("MARKET");
            Map<String, Long> cropAliases = aliases("CROP");
            Map<String, Long> ownMarkets = ownMarkets();
            Map<String, Long> ownCrops = ownCrops();
            Map<Long, String> marketCodes = codes("SELECT id, code FROM markets WHERE active = TRUE");
            Map<Long, String> cropCodes = codes("SELECT id, code FROM crops WHERE active = TRUE");
            Map<String, String[]> unmatched = new LinkedHashMap<>(); // kind|normalised -> [name, district, count]
            LocalDate today = PriceQueryService.today();

            List<Row> rows = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (FeedRecord r : inState) {
                Long marketId = NameMatcher.match(r.market(), marketAliases, ownMarkets);
                if (marketId == null) {
                    marketId = NameMatcher.match(NameMatcher.withoutMarketWords(r.market()), marketAliases, ownMarkets);
                }
                Long cropId = NameMatcher.match(r.commodity(), cropAliases, ownCrops);
                if (marketId == null) {
                    remember(unmatched, "MARKET", r.market(), r.district());
                }
                if (cropId == null) {
                    remember(unmatched, "CROP", r.commodity(), null);
                }
                if (marketId == null || cropId == null) {
                    c[5]++;
                    continue;
                }
                if (marketId == NameMatcher.IGNORE || cropId == NameMatcher.IGNORE
                        || !marketCodes.containsKey(marketId) || !cropCodes.containsKey(cropId)) {
                    c[6]++;
                    continue;
                }
                c[2]++;
                LocalDate date = parseDate(r.arrivalDate());
                BigDecimal min = price(r.minPrice());
                BigDecimal max = price(r.maxPrice());
                BigDecimal modal = price(r.modalPrice());
                if (date == null || date.isAfter(today) || min == null || max == null || modal == null
                        || min.compareTo(modal) > 0 || modal.compareTo(max) > 0) {
                    c[7]++;
                    continue;
                }
                String variety = r.variety().isBlank() || r.variety().equalsIgnoreCase("other") ? "Other"
                        : clean(r.variety());
                String key = date + "|" + marketId + "|" + cropId + "|" + variety.toLowerCase(Locale.ROOT);
                if (!seen.add(key)) {
                    c[7]++; // same market, crop, variety and day twice (e.g. two grades): keep the first
                    continue;
                }
                rows.add(new Row(date, marketCodes.get(marketId), cropCodes.get(cropId), variety, min, max, modal));
            }
            saveUnmatched(unmatched);

            if (rows.isEmpty()) {
                status = c[1] == 0 ? "NO_DATA" : "OK";
                message = c[1] == 0
                        ? "data.gov.in returned no " + props.state() + " prices right now. The feed is updated during the day; the next run will try again."
                        : "Nothing new to save. See the names below that are not matched yet.";
            } else {
                String stamp = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                String reference = "data.gov.in API, resource " + props.resourceId() + ", fetched " + stamp + " IST ("
                        + ("AUTO".equals(trigger) ? "automatic daily import" : "Import now") + ")";
                String fileName = "data.gov.in-" + stamp.replace(' ', '-').replace(":", "") + ".csv";
                for (int from = 0; from < rows.size(); from += PriceImportService.MAX_ROWS) {
                    List<Row> chunk = rows.subList(from, Math.min(rows.size(), from + PriceImportService.MAX_ROWS));
                    ImportResult result = importer.importCsv(toCsv(chunk), fileName, SOURCE_CODE, reference, adminId,
                            null);
                    if (!result.ok()) {
                        throw new FeedException("The importer rejected a row (" + result.errors().get(0).code()
                                + "). Nothing from this part was saved.");
                    }
                    c[3] += result.rowsImported();
                    c[4] += result.rowsDuplicate();
                    if (result.rowsImported() == 0) {
                        // only duplicates: don't fill the uploads list with empty uploads
                        jdbc.update("DELETE FROM price_import_batches WHERE id = ?", result.batchId());
                    } else {
                        batchId = result.batchId();
                    }
                }
                status = "OK";
                message = c[3] + (c[3] == 1 ? " new price saved" : " new prices saved") + (c[4] > 0 ? ", " + c[4] + " were already stored" : "") + ".";
            }
        } catch (FeedException e) {
            status = "FAILED";
            message = client.hideKey(e.getMessage());
        } catch (RuntimeException e) {
            status = "FAILED";
            message = "Unexpected problem (" + e.getClass().getSimpleName() + "). Details are in the backend log.";
            log.warn("Daily price import failed: {}", client.hideKey(String.valueOf(e.getMessage())));
        }
        finishRun(runId, status, c, batchId, message);
        audit.log(adminId, AuditService.PRICE_FEED_RUN, "PRICE_FETCH_RUN", runId,
                trigger + " " + status + ": " + message, null);
        log.info("Daily price import ({}) {}: {}", trigger, status, message);
        return findRun(runId);
    }

    // ------------------------------------------------------------------ status and aliases

    public Status status() {
        Instant next = null;
        String cron = props.cron();
        if (cron != null && !cron.isBlank() && !"-".equals(cron.trim()) && CronExpression.isValidExpression(cron)) {
            ZonedDateTime n = CronExpression.parse(cron).next(ZonedDateTime.now(ZoneId.of(props.zone())));
            next = n == null ? null : n.toInstant();
        }
        return new Status(props.keyConfigured(), cron, props.zone(), props.keyConfigured() ? next : null,
                props.state(), props.resourceId(), running.get(), recentRuns(), unmatched(), aliasList());
    }

    public Alias addAlias(AliasRequest req, long adminId) {
        String kind = req.kind() == null ? "" : req.kind().trim().toUpperCase(Locale.ROOT);
        if (!kind.equals("MARKET") && !kind.equals("CROP")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "KIND_INVALID", "kind must be MARKET or CROP");
        }
        String name = req.externalName() == null ? "" : req.externalName().trim();
        String normalized = NameMatcher.normalize(name);
        if (normalized.isEmpty() || normalized.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NAME_INVALID", "Name must have 1 to 120 letters");
        }
        boolean ignore = Boolean.TRUE.equals(req.ignore());
        Long target = ignore ? null : req.targetId();
        if (!ignore) {
            String table = kind.equals("MARKET") ? "markets" : "crops";
            Integer exists = target == null ? 0
                    : jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE id = ?", Integer.class, target);
            if (exists == null || exists == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, kind + "_NOT_FOUND",
                        kind.equals("MARKET") ? "Market not found" : "Crop not found");
            }
        }
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM price_feed_aliases WHERE kind = ? AND external_name = ?", Integer.class,
                kind, normalized);
        if (dup != null && dup > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ALIAS_EXISTS", "This name is already matched");
        }
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        Long marketId = kind.equals("MARKET") ? target : null;
        Long cropId = kind.equals("CROP") ? target : null;
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO price_feed_aliases (kind, external_name, market_id, crop_id, created_by)
                    VALUES (?, ?, ?, ?, ?)
                    """, new String[] {"id"});
            ps.setString(1, kind);
            ps.setString(2, normalized);
            ps.setObject(3, marketId);
            ps.setObject(4, cropId);
            ps.setLong(5, adminId);
            return ps;
        }, keys);
        long id = keys.getKey().longValue();
        jdbc.update("DELETE FROM price_feed_unmatched WHERE kind = ? AND normalized = ?", kind, normalized);
        audit.log(adminId, AuditService.PRICE_FEED_ALIAS_ADDED, "PRICE_FEED_ALIAS", id,
                kind + " '" + name + "' -> " + (ignore ? "ignored" : "id " + target), null);
        return aliasList().stream().filter(a -> a.id() == id).findFirst().orElseThrow();
    }

    public void deleteAlias(long id, long adminId) {
        int n = jdbc.update("DELETE FROM price_feed_aliases WHERE id = ?", id);
        if (n == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ALIAS_NOT_FOUND", "Name match not found");
        }
        audit.log(adminId, AuditService.PRICE_FEED_ALIAS_REMOVED, "PRICE_FEED_ALIAS", id, null, null);
    }

    // ------------------------------------------------------------------ helpers

    private Map<String, Long> aliases(String kind) {
        Map<String, Long> map = new HashMap<>();
        String col = kind.equals("MARKET") ? "market_id" : "crop_id";
        jdbc.query("SELECT external_name, " + col + " FROM price_feed_aliases WHERE kind = ?", rs -> {
            long id = rs.getLong(2);
            map.put(rs.getString(1), rs.wasNull() ? NameMatcher.IGNORE : id);
        }, kind);
        return map;
    }

    /** "Mandya APMC" -> "mandya". */
    private Map<String, Long> ownMarkets() {
        Map<String, Long> map = new HashMap<>();
        Set<String> clash = new HashSet<>();
        jdbc.query("SELECT id, name_en FROM markets WHERE active = TRUE", rs -> {
            String name = rs.getString(2).replaceAll("(?i)\\bAPMC\\b", "");
            put(map, clash, NameMatcher.normalize(name), rs.getLong(1));
        });
        clash.forEach(map::remove);
        return map;
    }

    /** "Tur (Red gram)" -> "turredgram", "tur", "redgram"; plus the code ("DRYCHILLI" -> "drychilli"). */
    private Map<String, Long> ownCrops() {
        Map<String, Long> map = new HashMap<>();
        Set<String> clash = new HashSet<>();
        jdbc.query("SELECT id, name_en, code FROM crops WHERE active = TRUE", rs -> {
            long id = rs.getLong(1);
            for (String cand : NameMatcher.candidates(rs.getString(2))) {
                put(map, clash, cand, id);
            }
            put(map, clash, NameMatcher.normalize(rs.getString(3)), id);
        });
        clash.forEach(map::remove);
        return map;
    }

    private static void put(Map<String, Long> map, Set<String> clash, String key, long id) {
        Long old = map.putIfAbsent(key, id);
        if (old != null && old != id) {
            clash.add(key);
        }
    }

    private Map<Long, String> codes(String sql) {
        Map<Long, String> map = new HashMap<>();
        jdbc.query(sql, rs -> {
            map.put(rs.getLong(1), rs.getString(2));
        });
        return map;
    }

    private static void remember(Map<String, String[]> unmatched, String kind, String name, String district) {
        String n = NameMatcher.normalize(name);
        if (n.isEmpty() || n.length() > 120) {
            return;
        }
        String[] e = unmatched.computeIfAbsent(kind + "|" + n, k -> new String[] {clean(name), clean(district), "0"});
        e[2] = String.valueOf(Integer.parseInt(e[2]) + 1);
    }

    /** The list shows the names that were not matched in the LAST run, so fixed names disappear. */
    private void saveUnmatched(Map<String, String[]> unmatched) {
        jdbc.update("DELETE FROM price_feed_unmatched");
        Timestamp now = Timestamp.from(Instant.now());
        unmatched.forEach((key, e) -> {
            String kind = key.substring(0, key.indexOf('|'));
            String normalized = key.substring(key.indexOf('|') + 1);
            int n = Integer.parseInt(e[2]);
            int updated = jdbc.update("""
                    UPDATE price_feed_unmatched SET seen_count = seen_count + ?, last_seen_at = ?
                    WHERE kind = ? AND normalized = ?
                    """, n, now, kind, normalized);
            if (updated == 0) {
                jdbc.update("""
                        INSERT INTO price_feed_unmatched (kind, external_name, normalized, district, seen_count, last_seen_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """, kind, e[0], normalized, e[1], n, now);
            }
        });
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        String t = s.replaceAll("[\\p{Cntrl}]", " ").trim();
        return t.length() > 60 ? t.substring(0, 60).trim() : t;
    }

    static LocalDate parseDate(String value) {
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                return LocalDate.parse(value.trim(), f);
            } catch (DateTimeParseException ignored) {
                // next format
            }
        }
        return null;
    }

    static BigDecimal price(String value) {
        try {
            BigDecimal p = new BigDecimal(value.trim().replace(",", ""));
            return p.signum() > 0 && p.compareTo(MAX_PRICE) <= 0 ? p.setScale(2, java.math.RoundingMode.HALF_UP) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Builds the same CSV the admin would upload, so the normal importer checks everything again. */
    private static String toCsv(List<Row> rows) {
        StringBuilder sb = new StringBuilder(String.join(",", com.smartkrishi.price.PriceCsvParser.HEADER)).append('\n');
        for (Row r : rows) {
            sb.append(r.date()).append(',').append(r.marketCode()).append(',').append(r.cropCode()).append(',')
                    .append(csvCell(r.variety())).append(',').append(r.min().toPlainString()).append(',')
                    .append(r.max().toPlainString()).append(',').append(r.modal().toPlainString()).append(",\n");
        }
        return sb.toString();
    }

    private static String csvCell(String s) {
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    private long startRun(String trigger, Long adminId) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO price_fetch_runs (trigger_type, triggered_by, status) VALUES (?, ?, 'RUNNING')",
                    new String[] {"id"});
            ps.setString(1, trigger);
            ps.setObject(2, adminId);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private void finishRun(long id, String status, int[] c, Long batchId, String message) {
        String msg = message == null ? null : message.substring(0, Math.min(500, message.length()));
        jdbc.update("""
                UPDATE price_fetch_runs SET finished_at = ?, status = ?, records_received = ?, records_state = ?,
                       rows_matched = ?, rows_imported = ?, rows_duplicate = ?, rows_unmatched = ?, rows_ignored = ?,
                       rows_invalid = ?, batch_id = ?, message = ?
                WHERE id = ?
                """, Timestamp.from(Instant.now()), status, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], batchId,
                msg, id);
    }

    private static final String RUN_SELECT = """
            SELECT r.*, u.full_name FROM price_fetch_runs r LEFT JOIN users u ON u.id = r.triggered_by
            """;

    private Run mapRun(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp fin = rs.getTimestamp("finished_at");
        long batch = rs.getLong("batch_id");
        Long batchId = rs.wasNull() ? null : batch;
        return new Run(rs.getLong("id"), rs.getTimestamp("started_at").toInstant(),
                fin == null ? null : fin.toInstant(), rs.getString("trigger_type"), rs.getString("full_name"),
                rs.getString("status"), rs.getInt("records_received"), rs.getInt("records_state"),
                rs.getInt("rows_matched"), rs.getInt("rows_imported"), rs.getInt("rows_duplicate"),
                rs.getInt("rows_unmatched"), rs.getInt("rows_ignored"), rs.getInt("rows_invalid"), batchId,
                rs.getString("message"));
    }

    private Run findRun(long id) {
        return jdbc.query(RUN_SELECT + " WHERE r.id = ?", (rs, i) -> mapRun(rs), id).get(0);
    }

    private List<Run> recentRuns() {
        return jdbc.query(RUN_SELECT + " ORDER BY r.id DESC LIMIT 10", (rs, i) -> mapRun(rs));
    }

    private List<Unmatched> unmatched() {
        return jdbc.query("""
                SELECT id, kind, external_name, district, seen_count, last_seen_at FROM price_feed_unmatched
                ORDER BY kind DESC, seen_count DESC, external_name LIMIT 300
                """, (rs, i) -> new Unmatched(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getInt(5), rs.getTimestamp(6).toInstant()));
    }

    private List<Alias> aliasList() {
        return jdbc.query("""
                SELECT a.id, a.kind, a.external_name, a.market_id, m.name_en AS market_name, a.crop_id,
                       c.name_en AS crop_name, a.created_by, a.created_at
                FROM price_feed_aliases a
                LEFT JOIN markets m ON m.id = a.market_id
                LEFT JOIN crops c ON c.id = a.crop_id
                ORDER BY a.kind DESC, a.external_name
                """, (rs, i) -> {
            long m = rs.getLong("market_id");
            Long marketId = rs.wasNull() ? null : m;
            long c = rs.getLong("crop_id");
            Long cropId = rs.wasNull() ? null : c;
            rs.getLong("created_by");
            boolean builtIn = rs.wasNull();
            return new Alias(rs.getLong("id"), rs.getString("kind"), rs.getString("external_name"), marketId,
                    rs.getString("market_name"), cropId, rs.getString("crop_name"), marketId == null && cropId == null,
                    builtIn, rs.getTimestamp("created_at").toInstant());
        });
    }
}
