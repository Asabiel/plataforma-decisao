package com.plataformadecisao.controlplane.kiedmn.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase.SaveKieDmnDraftCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieDmnDraftManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-21T22:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-dmn");
    private static final String XML = "<definitions/>";
    private static final KieDmnModelSummary SUMMARY = new KieDmnModelSummary(
        "https://plataforma-decisao.local/dmn/credito-dmn",
        "CreditoPF",
        List.of("Classificacao"),
        List.of("score")
    );

    private KieEngineRepositoryPort engineRepository;
    private KieDmnDraftRepositoryPort draftRepository;
    private DmnModelValidatorPort modelValidator;
    private KieDmnDraftManagementService service;

    @BeforeEach
    void setUp() {
        engineRepository = mock(KieEngineRepositoryPort.class);
        draftRepository = mock(KieDmnDraftRepositoryPort.class);
        modelValidator = mock(DmnModelValidatorPort.class);
        service = new KieDmnDraftManagementService(
            engineRepository,
            draftRepository,
            modelValidator,
            Clock.fixed(NOW, ZoneOffset.UTC),
            () -> "draft-uuid-1"
        );
    }

    @Test
    @DisplayName("Deve consultar rascunho DMN ou lançar 404 para motor ou rascunho ausente")
    void deveConsultarRascunhoOuLancarNotFound() {
        KieDmnDraft existing = new KieDmnDraft("draft-uuid-1", KEY, XML, SUMMARY, XML.length(), null, 0L, "analista", NOW, NOW);
        when(engineRepository.existsByEngineKey(KEY)).thenReturn(true);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(existing));

        assertThat(service.getByEngineKey(KEY)).isEqualTo(existing);

        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getByEngineKey(KEY))
            .isInstanceOf(KieDmnDraftNotFoundException.class)
            .extracting("code")
            .isEqualTo("KIE_DRAFT_NOT_FOUND");

        EngineKey missingEngine = new EngineKey("motor-inexistente");
        when(engineRepository.existsByEngineKey(missingEngine)).thenReturn(false);
        assertThatThrownBy(() -> service.getByEngineKey(missingEngine))
            .isInstanceOf(KieEngineNotFoundException.class)
            .extracting("code")
            .isEqualTo("KIE_ENGINE_NOT_FOUND");

        assertThatThrownBy(() -> service.getByEngineKey(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("engineKey");
    }

    @Test
    @DisplayName("Deve criar primeiro rascunho DMN válido e bloquear se expectedVersion != null")
    void deveCriarPrimeiroRascunho() {
        when(engineRepository.existsByEngineKey(KEY)).thenReturn(true);
        when(modelValidator.validateAndExtractSummary(XML)).thenReturn(SUMMARY);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        when(draftRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        KieDmnDraft saved = service.save(new SaveKieDmnDraftCommand(KEY, XML, null, "analista-1"));

        assertThat(saved.id()).isEqualTo("draft-uuid-1");
        assertThat(saved.modelSummary()).isEqualTo(SUMMARY);
        assertThat(saved.xmlSizeBytes()).isEqualTo(XML.length());
        assertThat(saved.updatedBy()).isEqualTo("analista-1");
        assertThat(saved.createdAt()).isEqualTo(NOW);
        verify(draftRepository).save(saved);

        assertThatThrownBy(() -> service.save(new SaveKieDmnDraftCommand(KEY, XML, 0L, "analista-1")))
            .isInstanceOf(KieDmnDraftConcurrencyException.class)
            .extracting("code")
            .isEqualTo("KIE_DRAFT_CONCURRENCY_CONFLICT");
    }

    @Test
    @DisplayName("Deve atualizar rascunho existente e validar 512 KB e motor inexistente")
    void deveAtualizarRascunhoEValidarLimites() {
        assertThatThrownBy(() -> service.save(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class);

        when(engineRepository.existsByEngineKey(KEY)).thenReturn(false);
        assertThatThrownBy(() -> service.save(new SaveKieDmnDraftCommand(KEY, XML, null, null)))
            .isInstanceOf(KieEngineNotFoundException.class);

        when(engineRepository.existsByEngineKey(KEY)).thenReturn(true);
        String tooBig = "x".repeat(KieDmnDraft.MAX_XML_BYTES + 1);
        assertThatThrownBy(() -> service.save(new SaveKieDmnDraftCommand(KEY, tooBig, null, null)))
            .isInstanceOf(KieDmnPayloadTooLargeException.class);
        verify(modelValidator, never()).validateAndExtractSummary(tooBig);

        KieDmnDraft existing = new KieDmnDraft("draft-uuid-1", KEY, XML, SUMMARY, XML.length(), null, 1L, "a1", NOW, NOW);
        String nextXml = "<definitions updated='true'/>";
        when(modelValidator.validateAndExtractSummary(nextXml)).thenReturn(SUMMARY);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(existing));
        when(draftRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        KieDmnDraft updated = service.save(new SaveKieDmnDraftCommand(KEY, nextXml, 1L, "revisor"));
        assertThat(updated.dmnXml()).isEqualTo(nextXml);
        assertThat(updated.updatedBy()).isEqualTo("revisor");

        assertThatThrownBy(() -> service.save(new SaveKieDmnDraftCommand(KEY, nextXml, 0L, "revisor")))
            .isInstanceOf(KieDmnDraftConcurrencyException.class);
    }
}
