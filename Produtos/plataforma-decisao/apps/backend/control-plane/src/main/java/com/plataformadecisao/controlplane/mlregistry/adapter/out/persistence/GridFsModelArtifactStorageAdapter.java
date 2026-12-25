package com.plataformadecisao.controlplane.mlregistry.adapter.out.persistence;

import com.mongodb.client.gridfs.model.GridFSFile;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelNotFoundException;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.ModelArtifactStoragePort;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Component;

/**
 * Armazenamento streaming de artefatos binários ML (até 50 MB) em MongoDB GridFS (US-028, RN-029).
 */
@Component
public class GridFsModelArtifactStorageAdapter implements ModelArtifactStoragePort {

    private final GridFsTemplate gridFsTemplate;

    public GridFsModelArtifactStorageAdapter(GridFsTemplate gridFsTemplate) {
        this.gridFsTemplate = gridFsTemplate;
    }

    @Override
    public String store(String filename, String contentType, byte[] bytes) {
        ObjectId id = gridFsTemplate.store(new ByteArrayInputStream(bytes), filename, contentType);
        return id.toHexString();
    }

    @Override
    public byte[] load(String storageId) {
        GridFSFile file = gridFsTemplate.findOne(Query.query(Criteria.where("_id").is(new ObjectId(storageId))));
        if (file == null) {
            throw new MlModelNotFoundException("Artefato ML não encontrado no GridFS: " + storageId);
        }
        GridFsResource resource = gridFsTemplate.getResource(file);
        try {
            return resource.getInputStream().readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao ler artefato ML do GridFS.", ex);
        }
    }

    @Override
    public void delete(String storageId) {
        gridFsTemplate.delete(Query.query(Criteria.where("_id").is(new ObjectId(storageId))));
    }
}
