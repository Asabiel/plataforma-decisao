package com.plataformadecisao.controlplane.regression.adapter.in.web;

import com.plataformadecisao.controlplane.regression.application.service.ScesimXmlParser;
import com.plataformadecisao.controlplane.regression.application.service.TestScenarioManagementService;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Importação (JSON, CSV e .scesim para KIE DMN) e exportação (JSON e CSV com neutralização de CSV Injection) (US-020).
 */
@Service
public class ScenarioImportExportService {

    public static final int MAX_IMPORT_BYTES = 2 * 1024 * 1024;
    public static final int MAX_IMPORT_SCENARIOS = 500;

    private final TestScenarioManagementService scenarioService;
    private final JsonMapper jsonMapper;

    public ScenarioImportExportService(TestScenarioManagementService scenarioService, JsonMapper jsonMapper) {
        this.scenarioService = scenarioService;
        this.jsonMapper = jsonMapper;
    }

    public record ImportResult(int importedCount, int skippedCount, List<String> errors) {
    }

    public record JsonScenarioItem(
        String name,
        String description,
        Map<String, Object> input,
        Map<String, Object> expectedOutput,
        Boolean expectedMatched,
        Boolean enabled
    ) {
    }

    public ImportResult importFile(String engineType, String engineKey, String filename, byte[] bytes, String actorId) {
        if (bytes == null || bytes.length == 0) {
            throw new InvalidScenarioException("VALIDATION_ERROR", "Arquivo de importação está vazio.");
        }
        if (bytes.length > MAX_IMPORT_BYTES) {
            throw new InvalidScenarioException("SCENARIO_PAYLOAD_TOO_LARGE", "Arquivo excede o limite de 2 MB.");
        }
        String lowerName = filename == null ? "" : filename.toLowerCase();
        String content = new String(bytes, StandardCharsets.UTF_8);

        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        if (lowerName.endsWith(".scesim")) {
            if (!TestScenarioManagementService.ENGINE_TYPE_KIE.equals(engineType)) {
                throw new InvalidScenarioException("INVALID_SCESIM_FORMAT", "Arquivos .scesim são suportados apenas em motores APACHE_KIE_DMN.");
            }
            List<ScesimXmlParser.ParsedScenario> parsed = ScesimXmlParser.parse(content);
            if (parsed.size() > MAX_IMPORT_SCENARIOS) {
                throw new InvalidScenarioException("SCENARIO_PAYLOAD_TOO_LARGE", "Importação excede o limite de 500 cenários.");
            }
            for (ScesimXmlParser.ParsedScenario item : parsed) {
                try {
                    scenarioService.create(engineType, engineKey, item.name(), item.description(),
                        item.input(), item.expectedOutput(), null, true, "SCESIM", actorId);
                    imported++;
                } catch (RuntimeException ex) {
                    skipped++;
                    errors.add(item.name() + ": " + ex.getMessage());
                }
            }
        } else if (lowerName.endsWith(".csv")) {
            List<JsonScenarioItem> items = parseCsv(content);
            if (items.size() > MAX_IMPORT_SCENARIOS) {
                throw new InvalidScenarioException("SCENARIO_PAYLOAD_TOO_LARGE", "Importação excede o limite de 500 cenários.");
            }
            for (JsonScenarioItem item : items) {
                try {
                    scenarioService.create(engineType, engineKey, item.name(), item.description(),
                        item.input(), item.expectedOutput(), item.expectedMatched(),
                        item.enabled() == null || item.enabled(), "CSV", actorId);
                    imported++;
                } catch (RuntimeException ex) {
                    skipped++;
                    errors.add(item.name() + ": " + ex.getMessage());
                }
            }
        } else if (lowerName.endsWith(".json") || content.trim().startsWith("[")) {
            List<JsonScenarioItem> items;
            try {
                items = jsonMapper.readValue(content, new TypeReference<>() {
                });
            } catch (Exception ex) {
                throw new InvalidScenarioException("VALIDATION_ERROR", "JSON de cenários inválido: " + ex.getMessage());
            }
            if (items.size() > MAX_IMPORT_SCENARIOS) {
                throw new InvalidScenarioException("SCENARIO_PAYLOAD_TOO_LARGE", "Importação excede o limite de 500 cenários.");
            }
            for (JsonScenarioItem item : items) {
                try {
                    scenarioService.create(engineType, engineKey, item.name(), item.description(),
                        item.input(), item.expectedOutput(), item.expectedMatched(),
                        item.enabled() == null || item.enabled(), "JSON", actorId);
                    imported++;
                } catch (RuntimeException ex) {
                    skipped++;
                    errors.add((item.name() == null ? "sem-nome" : item.name()) + ": " + ex.getMessage());
                }
            }
        } else {
            throw new InvalidScenarioException("VALIDATION_ERROR", "Formato não suportado. Use .json, .csv ou .scesim (DMN).");
        }
        return new ImportResult(imported, skipped, errors);
    }

    public String exportJson(List<TestScenario> scenarios) {
        List<JsonScenarioItem> items = scenarios.stream()
            .map(s -> new JsonScenarioItem(s.name(), s.description(), s.input(), s.expectedOutput(), s.expectedMatched(), s.enabled()))
            .toList();
        return jsonMapper.writeValueAsString(items);
    }

    public String exportCsv(List<TestScenario> scenarios) {
        StringBuilder sb = new StringBuilder();
        sb.append("name,description,inputJson,expectedOutputJson,expectedMatched,enabled\n");
        for (TestScenario s : scenarios) {
            sb.append(csvCell(s.name())).append(',')
                .append(csvCell(s.description() == null ? "" : s.description())).append(',')
                .append(csvCell(jsonMapper.writeValueAsString(s.input()))).append(',')
                .append(csvCell(jsonMapper.writeValueAsString(s.expectedOutput()))).append(',')
                .append(csvCell(s.expectedMatched() == null ? "" : s.expectedMatched().toString())).append(',')
                .append(s.enabled()).append('\n');
        }
        return sb.toString();
    }

    /** Neutraliza CSV Injection prefixando células iniciadas por '=', '+', '-', '@' com apóstrofo (RN-021). */
    public static String csvCell(String raw) {
        String value = raw == null ? "" : raw;
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private List<JsonScenarioItem> parseCsv(String csv) {
        String[] lines = csv.split("\\r?\\n");
        List<JsonScenarioItem> items = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            List<String> cols = splitCsvLine(line);
            if (cols.size() < 4) {
                throw new InvalidScenarioException("VALIDATION_ERROR", "Linha CSV %d inválida: mínimo de 4 colunas.".formatted(i + 1));
            }
            try {
                Map<String, Object> input = jsonMapper.readValue(cols.get(2), new TypeReference<LinkedHashMap<String, Object>>() {
                });
                Map<String, Object> expected = jsonMapper.readValue(cols.get(3), new TypeReference<LinkedHashMap<String, Object>>() {
                });
                Boolean matched = cols.size() > 4 && !cols.get(4).isBlank() ? Boolean.valueOf(cols.get(4).trim()) : null;
                Boolean enabled = cols.size() > 5 && !cols.get(5).isBlank() ? Boolean.valueOf(cols.get(5).trim()) : Boolean.TRUE;
                items.add(new JsonScenarioItem(cols.get(0), cols.get(1).isBlank() ? null : cols.get(1), input, expected, matched, enabled));
            } catch (Exception ex) {
                throw new InvalidScenarioException("VALIDATION_ERROR", "Erro ao ler JSON na linha CSV %d: %s".formatted(i + 1, ex.getMessage()));
            }
        }
        return items;
    }

    private static List<String> splitCsvLine(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    cur.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    cols.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
        }
        cols.add(cur.toString());
        return cols;
    }
}
