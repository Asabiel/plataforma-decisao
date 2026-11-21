package com.plataformadecisao.controlplane.ruleset.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.GetRuleDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação que orquestra a consulta e persistência de rascunhos de Tabelas de Decisão.
 */
public class RuleDraftManagementService implements GetRuleDraftUseCase, SaveRuleDraftUseCase {

    private static final Logger log = LoggerFactory.getLogger(RuleDraftManagementService.class);

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public RuleDraftManagementService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.clock = Objects.requireNonNull(clock);
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    @Override
    public RuleDraft getByEngineKey(String rawEngineKey) {
        EngineKey key = new EngineKey(rawEngineKey);
        if (!engineRepository.existsByEngineKey(key)) {
            throw new EngineNotFoundException(key.value());
        }
        return draftRepository.findByEngineKey(key)
            .orElseThrow(() -> new RuleDraftNotFoundException(key.value()));
    }

    @Override
    public RuleDraft save(SaveRuleDraftCommand command) {
        Objects.requireNonNull(command, "SaveRuleDraftCommand não pode ser nulo.");
        EngineKey key = new EngineKey(command.engineKey());

        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));

        DecisionTableDefinition validated = RuleContractValidator.validateAndNormalize(
            command.ruleDefinition(),
            engine.contract()
        );

        Instant now = Instant.now(clock);
        Optional<RuleDraft> existingOpt = draftRepository.findByEngineKey(key);

        RuleDraft draftToSave;
        if (existingOpt.isEmpty()) {
            if (command.expectedVersion() != null) {
                throw new RuleDraftConcurrencyException(key.value());
            }
            draftToSave = RuleDraft.createNew(
                idGenerator.get(),
                key,
                validated,
                command.updatedBy(),
                now
            );
        } else {
            draftToSave = existingOpt.get().update(
                validated,
                command.expectedVersion(),
                command.updatedBy(),
                now
            );
        }

        RuleDraft saved = draftRepository.save(draftToSave);
        log.info(
            "Rascunho de regras salvo com sucesso: engineKey={}, hitPolicy={}, rulesCount={}, version={}",
            saved.engineKey().value(),
            saved.ruleDefinition().hitPolicy(),
            saved.ruleDefinition().rules().size(),
            saved.version()
        );
        return saved;
    }
}
