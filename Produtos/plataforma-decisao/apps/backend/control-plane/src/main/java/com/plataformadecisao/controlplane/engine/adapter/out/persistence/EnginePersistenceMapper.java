package com.plataformadecisao.controlplane.engine.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.InputFieldSubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.OutputFieldSubdocument;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.util.List;

/**
 * Mapeador explícito entre o agregado {@link DecisionEngine} e {@link EngineDocument}.
 */
public class EnginePersistenceMapper {

    public EngineDocument toDocument(DecisionEngine domain) {
        EngineDocument doc = new EngineDocument();
        doc.setId(domain.id());
        doc.setEngineKey(domain.engineKey().value());
        doc.setName(domain.name());
        doc.setDescription(domain.description());
        doc.setInputFields(domain.contract().inputFields().stream()
            .map(f -> new InputFieldSubdocument(f.name(), f.type().name(), f.required(), f.description()))
            .toList());
        doc.setOutputFields(domain.contract().outputFields().stream()
            .map(f -> new OutputFieldSubdocument(f.name(), f.type().name(), f.description()))
            .toList());
        doc.setLatestPublishedVersion(domain.latestPublishedVersion());
        doc.setVersion(domain.version());
        doc.setCreatedAt(domain.createdAt());
        doc.setUpdatedAt(domain.updatedAt());
        return doc;
    }

    public DecisionEngine toDomain(EngineDocument doc) {
        List<InputFieldDefinition> inputFields = doc.getInputFields() == null
            ? List.of()
            : doc.getInputFields().stream()
                .map(f -> new InputFieldDefinition(
                    f.getName(),
                    FieldType.valueOf(f.getType()),
                    f.isRequired(),
                    f.getDescription()
                ))
                .toList();

        List<OutputFieldDefinition> outputFields = doc.getOutputFields() == null
            ? List.of()
            : doc.getOutputFields().stream()
                .map(f -> new OutputFieldDefinition(
                    f.getName(),
                    FieldType.valueOf(f.getType()),
                    f.getDescription()
                ))
                .toList();

        return new DecisionEngine(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            doc.getName(),
            doc.getDescription(),
            new EngineContract(inputFields, outputFields),
            doc.getLatestPublishedVersion(),
            doc.getVersion(),
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }
}
