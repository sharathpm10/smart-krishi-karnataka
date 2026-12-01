package com.smartkrishi.price;

import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.price.PriceDtos.BatchDto;
import com.smartkrishi.price.PriceDtos.ImportResult;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin-only price uploads (SecurityConfig limits /api/admin/** to ADMIN).
 * POST   /api/admin/prices/import       multipart form: file, sourceCode, sourceReference
 * GET    /api/admin/prices/imports      the last 50 uploads
 * DELETE /api/admin/prices/imports/{id} undo an upload (removes its prices)
 */
@RestController
@RequestMapping("/api/admin/prices")
public class AdminPriceController {

    private final PriceImportService importer;
    private final PriceQueryService prices;

    public AdminPriceController(PriceImportService importer, PriceQueryService prices) {
        this.importer = importer;
        this.prices = prices;
    }

    @PostMapping("/import")
    public ImportResult importCsv(@RequestParam("file") MultipartFile file,
                                  @RequestParam String sourceCode,
                                  @RequestParam String sourceReference,
                                  HttpServletRequest http) throws IOException {
        String reference = sourceReference.trim();
        if (reference.length() < 5 || reference.length() > 255) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SOURCE_REFERENCE_REQUIRED",
                    "Describe where these prices come from (5 to 255 characters)");
        }
        String name = file.getOriginalFilename() == null ? "upload.csv" : file.getOriginalFilename();
        if (file.isEmpty() || !name.toLowerCase().endsWith(".csv")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_NOT_CSV", "Choose a .csv file");
        }
        String safeName = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        if (safeName.length() > 200) {
            safeName = safeName.substring(safeName.length() - 200);
        }
        return importer.importCsv(readUtf8(file.getBytes()), safeName, sourceCode.trim().toUpperCase(), reference,
                CurrentUser.id(), http);
    }

    @GetMapping("/imports")
    public List<BatchDto> imports() {
        return prices.recentBatches();
    }

    @DeleteMapping("/imports/{id}")
    public Map<String, Integer> undo(@PathVariable long id, HttpServletRequest http) {
        return Map.of("pricesRemoved", importer.undoBatch(id, CurrentUser.id(), http));
    }

    /** Rejects files that are not UTF-8, so Kannada text or odd symbols are never silently garbled. */
    private static String readUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_NOT_UTF8",
                    "Save the file as \"CSV UTF-8\" in Excel and try again");
        }
    }
}
