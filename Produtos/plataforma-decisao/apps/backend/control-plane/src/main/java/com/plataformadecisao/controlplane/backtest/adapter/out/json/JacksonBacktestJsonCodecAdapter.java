package com.plataformadecisao.controlplane.backtest.adapter.out.json;

import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.InvalidBacktestConfigException;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestJsonCodecPort;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class JacksonBacktestJsonCodecAdapter implements BacktestJsonCodecPort {

    private final JsonMapper jsonMapper;

    public JacksonBacktestJsonCodecAdapter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public long countJsonArrayItems(Path file) {
        try {
            JsonNode root = jsonMapper.readTree(Files.readString(file, StandardCharsets.UTF_8));
            if (!root.isArray()) {
                throw new InvalidBacktestConfigException("Arquivo JSON deve ser um array de objetos.");
            }
            return root.size();
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao ler arquivo JSON de backtesting.", ex);
        }
    }

    @Override
    public List<Map<String, Object>> readJsonArray(Path file) {
        try {
            JsonNode root = jsonMapper.readTree(Files.readString(file, StandardCharsets.UTF_8));
            if (root.isArray()) {
                return jsonMapper.convertValue(root, new TypeReference<List<Map<String, Object>>>() {});
            }
            return List.of();
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao parsear array JSON de backtesting.", ex);
        }
    }

    @Override
    public String writeJson(Object value) {
        return jsonMapper.writeValueAsString(value);
    }
}
