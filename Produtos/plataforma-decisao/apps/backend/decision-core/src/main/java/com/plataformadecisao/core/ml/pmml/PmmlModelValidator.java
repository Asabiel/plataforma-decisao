package com.plataformadecisao.core.ml.pmml;

import com.plataformadecisao.core.ml.MlFieldSchema;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.MlModelMetadata;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Validador estrutural de documentos PMML 4.x com proteção anti-XXE estrita (US-028, RN-014, RN-029).
 */
public final class PmmlModelValidator {

    private PmmlModelValidator() {
    }

    public static MlModelMetadata validateAndExtract(String modelKey, int versionNumber, byte[] pmmlBytes, String checksumSha256) {
        if (pmmlBytes == null || pmmlBytes.length == 0) {
            throw new IllegalArgumentException("Artefato PMML vazio.");
        }
        Document doc = parseSecureXml(pmmlBytes);
        Element root = doc.getDocumentElement();
        if (root == null || !"PMML".equals(localName(root))) {
            throw new IllegalArgumentException("Documento XML inválido: elemento raiz deve ser <PMML>.");
        }
        String version = root.getAttribute("version");
        if (version == null || !version.trim().startsWith("4.")) {
            throw new IllegalArgumentException("Versão PMML não suportada: '" + version + "'. Esperado 4.x.");
        }

        Map<String, String> dataFieldTypes = new LinkedHashMap<>();
        NodeList dataFields = root.getElementsByTagNameNS("*", "DataField");
        for (int i = 0; i < dataFields.getLength(); i++) {
            Element df = (Element) dataFields.item(i);
            String name = df.getAttribute("name");
            String dataType = df.getAttribute("dataType");
            if (name != null && !name.isBlank()) {
                dataFieldTypes.put(name, (dataType == null || dataType.isBlank()) ? "double" : dataType.toLowerCase(Locale.ROOT));
            }
        }

        Element modelEl = findFirstChildElement(root, "Scorecard");
        String algorithm = "Scorecard";
        if (modelEl == null) {
            modelEl = findFirstChildElement(root, "RegressionModel");
            algorithm = "RegressionModel";
        }
        if (modelEl == null) {
            throw new IllegalArgumentException("PMML deve conter um modelo <Scorecard> ou <RegressionModel>.");
        }

        List<MlFieldSchema> inputs = new ArrayList<>();
        List<MlFieldSchema> outputs = new ArrayList<>();
        NodeList miningFields = modelEl.getElementsByTagNameNS("*", "MiningField");
        for (int i = 0; i < miningFields.getLength(); i++) {
            Element mf = (Element) miningFields.item(i);
            String name = mf.getAttribute("name");
            if (name == null || name.isBlank()) {
                continue;
            }
            String usage = mf.getAttribute("usageType");
            String normalizedUsage = (usage == null || usage.isBlank()) ? "active" : usage.trim().toLowerCase(Locale.ROOT);
            String type = dataFieldTypes.getOrDefault(name, "double");
            if ("target".equals(normalizedUsage) || "predicted".equals(normalizedUsage)) {
                outputs.add(new MlFieldSchema(name, type, true));
            } else if ("active".equals(normalizedUsage)) {
                inputs.add(new MlFieldSchema(name, type, true));
            }
        }

        NodeList outputFields = modelEl.getElementsByTagNameNS("*", "OutputField");
        for (int i = 0; i < outputFields.getLength(); i++) {
            Element of = (Element) outputFields.item(i);
            String name = of.getAttribute("name");
            if (name != null && !name.isBlank() && outputs.stream().noneMatch(o -> o.name().equals(name))) {
                String dt = of.getAttribute("dataType");
                outputs.add(new MlFieldSchema(name, (dt == null || dt.isBlank()) ? "double" : dt.toLowerCase(Locale.ROOT), false));
            }
        }

        if (inputs.isEmpty()) {
            throw new IllegalArgumentException("Modelo PMML deve declarar ao menos um MiningField ativo.");
        }
        if (outputs.isEmpty()) {
            outputs.add(new MlFieldSchema("score", "double", true));
        }

        return new MlModelMetadata(modelKey, versionNumber, MlModelFormat.PMML, checksumSha256, pmmlBytes.length, inputs, outputs, algorithm);
    }

    static Document parseSecureXml(byte[] xmlBytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new ByteArrayInputStream(xmlBytes));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalArgumentException("XML PMML inválido ou violação de segurança anti-XXE: " + e.getMessage(), e);
        }
    }

    static String localName(Node node) {
        String ln = node.getLocalName();
        return ln != null ? ln : node.getNodeName();
    }

    static Element findFirstChildElement(Element parent, String expectedLocalName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element el && expectedLocalName.equals(localName(el))) {
                return el;
            }
        }
        return null;
    }

    static List<Element> findChildElements(Element parent, String expectedLocalName) {
        List<Element> result = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element el && expectedLocalName.equals(localName(el))) {
                result.add(el);
            }
        }
        return result;
    }
}
