package com.plataformadecisao.controlplane.regression.application.service;

import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Parser XML seguro (anti-XXE) para importação de cenários Apache KIE {@code .scesim} (US-020, RN-014, RN-021).
 */
public final class ScesimXmlParser {

    public static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final Pattern DISALLOWED_PROLOG = Pattern.compile("<!\\s*(DOCTYPE|ENTITY)\\b", Pattern.CASE_INSENSITIVE);

    private ScesimXmlParser() {
    }

    public record ParsedScenario(String name, String description, Map<String, Object> input, Map<String, Object> expectedOutput) {
    }

    public static List<ParsedScenario> parse(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new InvalidScenarioException("INVALID_SCESIM_FORMAT", "Conteúdo XML .scesim vazio.");
        }
        int size = xml.getBytes(StandardCharsets.UTF_8).length;
        if (size > MAX_BYTES) {
            throw new InvalidScenarioException("SCENARIO_PAYLOAD_TOO_LARGE", "Arquivo .scesim excede o limite de 2 MB.");
        }
        if (DISALLOWED_PROLOG.matcher(xml).find()) {
            throw new InvalidScenarioException("DMN_SECURITY_VIOLATION", "XML .scesim rejeitado por conter DOCTYPE ou ENTITY (anti-XXE RN-014).");
        }

        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xml)));

            Map<String, FactMeta> factMetas = readFactMappings(doc);
            List<ParsedScenario> parsed = new ArrayList<>();
            NodeList scenarios = doc.getElementsByTagName("Scenario");
            for (int i = 0; i < scenarios.getLength(); i++) {
                Element scEl = (Element) scenarios.item(i);
                Map<String, Object> input = new LinkedHashMap<>();
                Map<String, Object> expected = new LinkedHashMap<>();
                String description = null;

                NodeList values = scEl.getElementsByTagName("FactMappingValue");
                for (int j = 0; j < values.getLength(); j++) {
                    Element vEl = (Element) values.item(j);
                    String factName = firstChildText(vEl, "factName");
                    String exprName = firstChildText(vEl, "expressionName");
                    String rawVal = firstChildText(vEl, "rawValue");
                    if ("Description".equalsIgnoreCase(factName) || "DESCRIPTION".equalsIgnoreCase(factName)) {
                        description = rawVal;
                        continue;
                    }
                    if (rawVal == null || rawVal.isBlank()) {
                        continue;
                    }
                    String key = exprName != null && !exprName.isBlank() ? exprName : factName;
                    if (key == null || key.isBlank()) {
                        continue;
                    }
                    FactMeta meta = factMetas.get(factName + "|" + (exprName == null ? "" : exprName));
                    String type = meta != null ? meta.type() : "GIVEN";
                    Object typedVal = parseScalar(rawVal);
                    if ("EXPECT".equalsIgnoreCase(type)) {
                        expected.put(key, typedVal);
                    } else if ("GIVEN".equalsIgnoreCase(type)) {
                        input.put(key, typedVal);
                    }
                }
                String scName = description != null && !description.isBlank()
                    ? description.trim()
                    : "Cenário SCESIM #" + (i + 1);
                parsed.add(new ParsedScenario(scName, description, input, expected));
            }
            if (parsed.isEmpty()) {
                throw new InvalidScenarioException("INVALID_SCESIM_FORMAT", "Nenhum elemento <Scenario> encontrado no arquivo .scesim.");
            }
            return parsed;
        } catch (InvalidScenarioException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidScenarioException("INVALID_SCESIM_FORMAT", "Falha ao interpretar XML .scesim: " + ex.getMessage());
        }
    }

    private record FactMeta(String type) {
    }

    private static Map<String, FactMeta> readFactMappings(Document doc) {
        Map<String, FactMeta> metas = new LinkedHashMap<>();
        NodeList nodes = doc.getElementsByTagName("FactMapping");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            String factName = firstChildText(el, "factName");
            String exprName = firstChildText(el, "expressionName");
            String type = firstChildText(el, "type");
            if (factName != null) {
                metas.put(factName + "|" + (exprName == null ? "" : exprName), new FactMeta(type == null ? "GIVEN" : type));
            }
        }
        return metas;
    }

    private static String firstChildText(Element parent, String tag) {
        NodeList list = parent.getElementsByTagName(tag);
        if (list.getLength() == 0) {
            return null;
        }
        Element child = (Element) list.item(0);
        // Evita pegar nós netos com mesmo nome
        if ("factName".equals(tag) || "expressionName".equals(tag) || "rawValue".equals(tag) || "type".equals(tag)) {
            NodeList nested = child.getElementsByTagName("name");
            if (nested.getLength() > 0) {
                return nested.item(0).getTextContent();
            }
        }
        return child.getTextContent();
    }

    private static Object parseScalar(String raw) {
        String s = raw.trim();
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) {
            return s.substring(1, s.length() - 1);
        }
        if ("true".equalsIgnoreCase(s)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(s)) {
            return Boolean.FALSE;
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException ignored) {
            return s;
        }
    }
}
