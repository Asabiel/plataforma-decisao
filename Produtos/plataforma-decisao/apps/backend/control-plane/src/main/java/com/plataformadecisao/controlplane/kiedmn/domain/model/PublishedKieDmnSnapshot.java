package com.plataformadecisao.controlplane.kiedmn.domain.model;

/**
 * Visão imutável de um snapshot DMN publicado para simulação no Sandbox com target PUBLISHED.
 */
public record PublishedKieDmnSnapshot(
    String engineKey,
    int versionNumber,
    String dmnXml
) {
}
