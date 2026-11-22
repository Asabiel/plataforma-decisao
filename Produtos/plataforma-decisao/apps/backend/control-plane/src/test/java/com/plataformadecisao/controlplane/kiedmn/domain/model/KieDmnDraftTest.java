package com.plataformadecisao.controlplane.kiedmn.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidDmnModelException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase.SaveKieDmnDraftCommand;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieDmnDraftTest {

    private static final Instant NOW = Instant.parse("2026-11-21T22:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-dmn");
    private static final KieDmnModelSummary SUMMARY = new KieDmnModelSummary(
        "  https://plataforma-decisao.local/dmn/credito-dmn  ",
        "  CreditoPF  ",
        List.of("Classificacao"),
        List.of("score")
    );
    private static final String XML = "<definitions/>";

    @Test
    @DisplayName("Deve normalizar KieDmnModelSummary e rejeitar namespace/name vazios")
    void deveValidarModelSummary() {
        assertThat(SUMMARY.modelNamespace()).isEqualTo("https://plataforma-decisao.local/dmn/credito-dmn");
        assertThat(SUMMARY.modelName()).isEqualTo("CreditoPF");
        assertThat(SUMMARY.decisionNames()).containsExactly("Classificacao");
        assertThat(SUMMARY.inputDataNames()).containsExactly("score");

        KieDmnModelSummary emptyLists = new KieDmnModelSummary("urn:dmn", "M", null, null);
        assertThat(emptyLists.decisionNames()).isEmpty();
        assertThat(emptyLists.inputDataNames()).isEmpty();

        assertThatThrownBy(() -> new KieDmnModelSummary(" ", "M", List.of("D"), List.of()))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("modelNamespace");
        assertThatThrownBy(() -> new KieDmnModelSummary(null, "M", List.of("D"), List.of()))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("modelNamespace");
        assertThatThrownBy(() -> new KieDmnModelSummary("urn:dmn", " ", List.of("D"), List.of()))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("modelName");
        assertThatThrownBy(() -> new KieDmnModelSummary("urn:dmn", null, List.of("D"), List.of()))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("modelName");
    }

    @Test
    @DisplayName("Deve criar e atualizar KieDmnDraft validando 512 KB exato e controle otimista")
    void deveCriarEAtualizarDraft() {
        KieDmnDraft draft = KieDmnDraft.createNew(" draft-1 ", KEY, XML, SUMMARY, "  analista  ", NOW);

        assertThat(draft.id()).isEqualTo("draft-1");
        assertThat(draft.engineKey()).isEqualTo(KEY);
        assertThat(draft.xmlSizeBytes()).isEqualTo(XML.length());
        assertThat(draft.updatedBy()).isEqualTo("analista");
        assertThat(draft.version()).isNull();

        KieDmnDraft persisted = new KieDmnDraft(
            draft.id(), KEY, XML, SUMMARY, draft.xmlSizeBytes(), 1, 0L, "   ", NOW, NOW
        );
        assertThat(persisted.updatedBy()).isNull();
        assertThat(persisted.basedOnVersion()).isEqualTo(1);

        Instant later = NOW.plusSeconds(60);
        KieDmnDraft updated = persisted.update("<definitions updated='true'/>", SUMMARY, 0L, "revisor", later);
        assertThat(updated.updatedBy()).isEqualTo("revisor");
        assertThat(updated.updatedAt()).isEqualTo(later);

        // Exato limite de 512 KB (524.288 bytes) deve passar
        String exactMax = "a".repeat(KieDmnDraft.MAX_XML_BYTES);
        assertThat(KieDmnDraft.calculateUtf8SizeBytes(exactMax)).isEqualTo(KieDmnDraft.MAX_XML_BYTES);

        // 512 KB + 1 byte deve rejeitar (RN-014)
        String oneByteOver = "a".repeat(KieDmnDraft.MAX_XML_BYTES + 1);
        assertThatThrownBy(() -> KieDmnDraft.createNew("d1", KEY, oneByteOver, SUMMARY, null, NOW))
            .isInstanceOf(KieDmnPayloadTooLargeException.class)
            .satisfies(ex -> {
                KieDmnPayloadTooLargeException p = (KieDmnPayloadTooLargeException) ex;
                assertThat(p.getCode()).isEqualTo("DMN_PAYLOAD_TOO_LARGE");
                assertThat(p.getActualBytes()).isEqualTo(KieDmnDraft.MAX_XML_BYTES + 1);
                assertThat(p.getMaxBytes()).isEqualTo(KieDmnDraft.MAX_XML_BYTES);
            });
    }

    @Test
    @DisplayName("Deve validar invariantes de KieDmnDraft, comandos e exceções de domínio")
    void deveValidarInvariantesEExcecoes() {
        assertThatThrownBy(() -> KieDmnDraft.calculateUtf8SizeBytes(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("dmnXml");
        assertThatThrownBy(() -> KieDmnDraft.calculateUtf8SizeBytes("   "))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("dmnXml");

        assertThatThrownBy(() -> new KieDmnDraft(" ", KEY, XML, SUMMARY, 10, null, 0L, null, NOW, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("id");
        assertThatThrownBy(() -> new KieDmnDraft("d1", KEY, " ", SUMMARY, 10, null, 0L, null, NOW, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("dmnXml");
        assertThatThrownBy(() -> new KieDmnDraft("d1", KEY, XML, SUMMARY, 0, null, 0L, null, NOW, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("xmlSizeBytes");
        assertThatThrownBy(() -> new KieDmnDraft("d1", KEY, XML, SUMMARY, KieDmnDraft.MAX_XML_BYTES + 1, null, 0L, null, NOW, NOW))
            .isInstanceOf(KieDmnPayloadTooLargeException.class);

        KieDmnDraft withNullVersion = KieDmnDraft.createNew("d1", KEY, XML, SUMMARY, null, NOW);
        assertThatThrownBy(() -> withNullVersion.update(XML, SUMMARY, 0L, null, NOW))
            .isInstanceOf(KieDmnDraftConcurrencyException.class);

        KieDmnDraft versioned = new KieDmnDraft("d1", KEY, XML, SUMMARY, 10, null, 2L, null, NOW, NOW);
        assertThatThrownBy(() -> versioned.update(XML, SUMMARY, null, null, NOW))
            .isInstanceOf(KieDmnDraftConcurrencyException.class);
        assertThatThrownBy(() -> versioned.update(XML, SUMMARY, 1L, null, NOW))
            .isInstanceOf(KieDmnDraftConcurrencyException.class);

        assertThatThrownBy(() -> new SaveKieDmnDraftCommand(null, XML, null, "actor"))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("engineKey");

        InvalidDmnModelException invalid = new InvalidDmnModelException("Erro DMN", null);
        assertThat(invalid.getCode()).isEqualTo("INVALID_DMN_MODEL");
        assertThat(invalid.getDiagnostics()).isEmpty();

        KieDmnSecurityViolationException sec = new KieDmnSecurityViolationException("XXE bloqueado");
        assertThat(sec.getCode()).isEqualTo("DMN_SECURITY_VIOLATION");
    }
}
