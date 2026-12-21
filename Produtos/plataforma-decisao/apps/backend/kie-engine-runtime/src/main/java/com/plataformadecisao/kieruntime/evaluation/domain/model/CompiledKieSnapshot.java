package com.plataformadecisao.kieruntime.evaluation.domain.model;

/**
 * Handle opaco de domínio representando um snapshot DMN já pré-compilado em memória.
 * A implementação concreta de infraestrutura encapsula {@code DMNRuntime} e {@code DMNModel}.
 */
public interface CompiledKieSnapshot {

    CompiledKieSnapshotMetadata metadata();
}
