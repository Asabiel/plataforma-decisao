package com.plataformadecisao.controlplane.kiedmn.application.service;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação que orquestra a consulta e persistência segura de rascunhos (.dmn) DMN.
 */
public class KieDmnDraftManagementService implements GetKieDmnDraftUseCase, SaveKieDmnDraftUseCase {

    private static final Logger log = LoggerFactory.getLogger(KieDmnDraftManagementService.class);

    private final KieEngineRepositoryPort engineRepository;
    private final KieDmnDraftRepositoryPort draftRepository;
    private final DmnModelValidatorPort modelValidator;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public KieDmnDraftManagementService(
        KieEngineRepositoryPort engineRepository,
        KieDmnDraftRepositoryPort draftRepository,
        DmnModelValidatorPort modelValidator,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository, "engineRepository é obrigatório.");
        this.draftRepository = Objects.requireNonNull(draftRepository, "draftRepository é obrigatório.");
        this.modelValidator = Objects.requireNonNull(modelValidator, "modelValidator é obrigatório.");
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório.");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator é obrigatório.");
    }

    @Override
    public KieDmnDraft getByEngineKey(EngineKey engineKey) {
        if (engineKey == null) {
            throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
        }
        if (!engineRepository.existsByEngineKey(engineKey)) {
            throw new KieEngineNotFoundException(engineKey.value());
        }
        return draftRepository.findByEngineKey(engineKey)
            .orElseThrow(() -> new KieDmnDraftNotFoundException(engineKey.value()));
    }

    @Override
    public KieDmnDraft save(SaveKieDmnDraftCommand command) {
        if (command == null) {
            throw new InvalidKieEngineMetadataException("command", "Dados do rascunho DMN são obrigatórios.");
        }
        EngineKey key = command.engineKey();
        if (!engineRepository.existsByEngineKey(key)) {
            throw new KieEngineNotFoundException(key.value());
        }

        KieDmnDraft.calculateUtf8SizeBytes(command.dmnXml());
        KieDmnModelSummary summary = modelValidator.validateAndExtractSummary(command.dmnXml());

        Instant now = clock.instant();
        Optional<KieDmnDraft> existingOpt = draftRepository.findByEngineKey(key);

        KieDmnDraft toSave;
        if (existingOpt.isEmpty()) {
            if (command.expectedVersion() != null) {
                throw new KieDmnDraftConcurrencyException(key.value());
            }
            toSave = KieDmnDraft.createNew(
                idGenerator.get(),
                key,
                command.dmnXml(),
                summary,
                command.updatedBy(),
                now
            );
        } else {
            toSave = existingOpt.get().update(
                command.dmnXml(),
                summary,
                command.expectedVersion(),
                command.updatedBy(),
                now
            );
        }

        KieDmnDraft saved = draftRepository.save(toSave);
        log.info(
            "Rascunho DMN salvo: engineKey={}, xmlSizeBytes={}, decisionsCount={}, version={}",
            saved.engineKey().value(),
            saved.xmlSizeBytes(),
            saved.modelSummary().decisionNames().size(),
            saved.version()
        );
        return saved;
    }
}
