package com.plataformadecisao.kieruntime.evaluation.adapter.out.kie;

import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotCompilationException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotSecurityException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieDmnCompilerPort;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
import org.kie.dmn.core.internal.utils.DMNRuntimeBuilder;
import org.kie.internal.io.ResourceFactory;
import org.springframework.stereotype.Component;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Adapter de pré-compilação segura de modelos DMN ({@code kie-dmn-core}) com proteção anti-XXE
 * e teto de 512 KB (RN-014), executado exclusivamente na borda de carga/hot-reload (RN-015).
 */
@Component
public class KieDmnCompilerAdapter implements KieDmnCompilerPort {

    public static final int MAX_DMN_XML_BYTES = 524_288;

    private static final Pattern DISALLOWED_XML_PROLOG = Pattern.compile(
        "<!\\s*(DOCTYPE|ENTITY)\\b",
        Pattern.CASE_INSENSITIVE
    );

    @Override
    public CompiledKieSnapshot compile(KieDmnSnapshotCandidate candidate, Instant loadedAt) {
        String dmnXml = candidate.dmnXml();
        byte[] xmlBytes = dmnXml.getBytes(StandardCharsets.UTF_8);
        if (xmlBytes.length > MAX_DMN_XML_BYTES) {
            throw new KieSnapshotSecurityException(
                "XML DMN rejeitado por exceder o limite máximo de %d bytes (512 KB) (RN-014)."
                    .formatted(MAX_DMN_XML_BYTES)
            );
        }

        enforceXmlSecurity(dmnXml);

        long startedAtNanos = System.nanoTime();
        DMNRuntime runtime = buildRuntime(candidate, xmlBytes);
        DMNModel model = validateCompiledModel(runtime);
        double compilationTimeMs = Math.max(
            0.01,
            Math.round(((System.nanoTime() - startedAtNanos) / 1_000_000.0) * 100.0) / 100.0
        );

        List<String> decisionNames = model.getDecisions().stream()
            .map(DecisionNode::getName)
            .filter(name -> name != null && !name.isBlank())
            .sorted()
            .toList();

        CompiledKieSnapshotMetadata metadata = new CompiledKieSnapshotMetadata(
            candidate.engineKey(),
            KieRuntimeIdentity.ENGINE_TYPE,
            candidate.versionNumber(),
            candidate.checksumSha256(),
            model.getNamespace(),
            model.getName(),
            decisionNames,
            compilationTimeMs,
            loadedAt,
            candidate.auditPolicy()
        );
        return new CompiledKieHandle(metadata, runtime, model);
    }

    private void enforceXmlSecurity(String dmnXml) {
        if (DISALLOWED_XML_PROLOG.matcher(dmnXml).find()) {
            throw new KieSnapshotSecurityException(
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
            builder.setErrorHandler(new StrictXmlErrorHandler());
            builder.parse(new InputSource(new StringReader(dmnXml)));
        } catch (ParserConfigurationException ex) {
            throw new IllegalStateException("Falha ao inicializar parser XML seguro.", ex);
        } catch (SAXException ex) {
            String msg = ex.getMessage() == null ? "XML malformado." : ex.getMessage();
            if (msg.toUpperCase().contains("DOCTYPE")) {
                throw new KieSnapshotSecurityException("XML DMN rejeitado pela política anti-XXE: " + msg);
            }
            throw new KieSnapshotCompilationException("Conteúdo XML DMN sintaticamente inválido.", List.of(msg));
        } catch (IOException ex) {
            throw new KieSnapshotCompilationException(
                "Falha ao ler conteúdo XML DMN.",
                List.of(ex.getMessage() == null ? "Erro de leitura XML." : ex.getMessage())
            );
        }
    }

    private DMNRuntime buildRuntime(KieDmnSnapshotCandidate candidate, byte[] xmlBytes) {
        try {
            String sourcePath = candidate.engineKey().value() + "/v" + candidate.versionNumber() + ".dmn";
            Resource resource = ResourceFactory.newByteArrayResource(xmlBytes)
                .setSourcePath(sourcePath)
                .setResourceType(ResourceType.DMN);

            return DMNRuntimeBuilder.fromDefaults()
                .buildConfiguration()
                .fromResources(List.of(resource))
                .getOrElseThrow(ex -> new KieSnapshotCompilationException(
                    "Não foi possível compilar o modelo DMN.",
                    List.of(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())
                ));
        } catch (KieSnapshotCompilationException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new KieSnapshotCompilationException(
                "Erro ao interpretar ou compilar o modelo DMN.",
                List.of(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())
            );
        }
    }

    private DMNModel validateCompiledModel(DMNRuntime runtime) {
        List<DMNModel> models = runtime.getModels();
        if (models == null || models.isEmpty()) {
            throw new KieSnapshotCompilationException(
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
            throw new KieSnapshotCompilationException(
                "O modelo DMN contém erros estruturais ou de expressão FEEL.",
                diagnostics
            );
        }

        if (model.getDecisions() == null || model.getDecisions().isEmpty()) {
            throw new KieSnapshotCompilationException(
                "O modelo DMN deve definir ao menos 1 decisão.",
                List.of("Nenhuma decisão (<decision>) encontrada no modelo DMN.")
            );
        }

        if (model.getNamespace() == null || model.getNamespace().isBlank()
            || model.getName() == null || model.getName().isBlank()) {
            throw new KieSnapshotCompilationException(
                "O elemento <definitions> do modelo DMN deve informar namespace e name válidos.",
                List.of("Atributos namespace e name em <definitions> são obrigatórios.")
            );
        }
        return model;
    }

    private static final class StrictXmlErrorHandler implements ErrorHandler {

        @Override
        public void warning(SAXParseException exception) {
            // Ignora avisos não fatais do parser XML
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
