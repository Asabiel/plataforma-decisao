package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidDmnModelException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.kie.api.io.Resource;
import org.kie.api.io.ResourceType;
import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.api.core.DMNModel;
import org.kie.dmn.api.core.DMNRuntime;
import org.kie.dmn.api.core.ast.DecisionNode;
import org.kie.dmn.api.core.ast.InputDataNode;
import org.kie.dmn.core.internal.utils.DMNRuntimeBuilder;
import org.kie.internal.io.ResourceFactory;
import org.springframework.stereotype.Component;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Adapter de infraestrutura para proteção XML anti-XXE, compilação KIE DMN
 * e extração de metadados estruturais do modelo (.dmn) (RN-014, US-010).
 */
@Component
public class KieDmnModelValidatorAdapter implements DmnModelValidatorPort {

    private static final Pattern DISALLOWED_XML_PROLOG = Pattern.compile(
        "<!\\s*(DOCTYPE|ENTITY)\\b",
        Pattern.CASE_INSENSITIVE
    );

    @Override
    public KieDmnModelSummary validateAndExtractSummary(String dmnXml) {
        DMNModel model = compileValidatedModel(dmnXml).model();
        return extractSummary(model);
    }

    CompiledKieDmn compileValidatedModel(String dmnXml) {
        KieDmnDraft.calculateUtf8SizeBytes(dmnXml);
        enforceXmlSecurity(dmnXml);
        return compileDmnModel(dmnXml);
    }

    record CompiledKieDmn(DMNRuntime runtime, DMNModel model) {
    }

    private void enforceXmlSecurity(String dmnXml) {
        if (DISALLOWED_XML_PROLOG.matcher(dmnXml).find()) {
            throw new KieDmnSecurityViolationException(
                "XML DMN rejeitado por conter declaração DOCTYPE ou ENTITY não permitida (proteção anti-XXE RN-014)."
            );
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
            factory.setNamespaceAware(true);

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new SilentXmlErrorHandler());
            builder.parse(new InputSource(new StringReader(dmnXml)));
        } catch (ParserConfigurationException ex) {
            throw new IllegalStateException("Falha ao inicializar parser XML seguro.", ex);
        } catch (SAXException ex) {
            String msg = ex.getMessage() == null ? "XML malformado." : ex.getMessage();
            if (msg.toUpperCase().contains("DOCTYPE")) {
                throw new KieDmnSecurityViolationException(
                    "XML DMN rejeitado pela política anti-XXE: " + msg
                );
            }
            throw new InvalidDmnModelException(
                "Conteúdo XML DMN sintaticamente inválido.",
                List.of(msg)
            );
        } catch (IOException ex) {
            throw new InvalidDmnModelException(
                "Falha ao ler conteúdo XML DMN.",
                List.of(ex.getMessage() == null ? "Erro de leitura XML." : ex.getMessage())
            );
        }
    }

    private CompiledKieDmn compileDmnModel(String dmnXml) {
        try {
            Resource resource = ResourceFactory.newByteArrayResource(dmnXml.getBytes(StandardCharsets.UTF_8))
                .setSourcePath("draft/model.dmn")
                .setResourceType(ResourceType.DMN);

            DMNRuntime runtime = DMNRuntimeBuilder.fromDefaults()
                .buildConfiguration()
                .fromResources(List.of(resource))
                .getOrElseThrow(ex -> new InvalidDmnModelException(
                    "Não foi possível compilar o modelo DMN.",
                    List.of(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())
                ));

            List<DMNModel> models = runtime.getModels();
            if (models == null || models.isEmpty()) {
                throw new InvalidDmnModelException(
                    "O XML enviado não representa um modelo DMN válido (<definitions>).",
                    List.of("Nenhum modelo DMN identificado pelo compilador Apache KIE.")
                );
            }

            DMNModel model = models.getFirst();
            if (model.hasErrors()) {
                List<String> diagnostics = model.getMessages(DMNMessage.Severity.ERROR).stream()
                    .map(DMNMessage::getMessage)
                    .toList();
                if (diagnostics.isEmpty()) {
                    diagnostics = model.getMessages().stream()
                        .map(DMNMessage::getMessage)
                        .toList();
                }
                throw new InvalidDmnModelException(
                    "O modelo DMN contém erros estruturais ou de expressão FEEL.",
                    diagnostics
                );
            }

            if (model.getDecisions() == null || model.getDecisions().isEmpty()) {
                throw new InvalidDmnModelException(
                    "O modelo DMN deve definir ao menos 1 decisão.",
                    List.of("Nenhuma decisão (<decision>) encontrada no modelo DMN.")
                );
            }

            if (model.getNamespace() == null || model.getNamespace().isBlank()
                || model.getName() == null || model.getName().isBlank()) {
                throw new InvalidDmnModelException(
                    "O elemento <definitions> do modelo DMN deve informar namespace e name válidos.",
                    List.of("Atributos namespace e name em <definitions> são obrigatórios.")
                );
            }
            return new CompiledKieDmn(runtime, model);
        } catch (InvalidDmnModelException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new InvalidDmnModelException(
                "Erro ao interpretar ou compilar o modelo DMN.",
                List.of(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())
            );
        }
    }

    private KieDmnModelSummary extractSummary(DMNModel model) {
        List<String> decisions = model.getDecisions().stream()
            .map(DecisionNode::getName)
            .filter(name -> name != null && !name.isBlank())
            .sorted()
            .toList();
        List<String> inputs = model.getInputs() == null
            ? List.of()
            : model.getInputs().stream()
                .map(InputDataNode::getName)
                .filter(name -> name != null && !name.isBlank())
                .sorted()
                .toList();
        return new KieDmnModelSummary(
            model.getNamespace(),
            model.getName(),
            decisions,
            inputs
        );
    }

    private static final class SilentXmlErrorHandler implements ErrorHandler {

        @Override
        public void warning(SAXParseException exception) {
            // Ignora avisos não fatais de parser XML
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}
