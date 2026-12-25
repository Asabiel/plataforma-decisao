package com.plataformadecisao.controlplane.mlregistry.adapter.in.web;

import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelBindingService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService.CreateModelCommand;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService.DownloadedArtifact;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModel;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelVersion;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class MlModelController {

    private final MlModelRegistryService registryService;
    private final MlModelBindingService bindingService;
    private final CurrentActorPort currentActorPort;

    public MlModelController(
        MlModelRegistryService registryService,
        MlModelBindingService bindingService,
        CurrentActorPort currentActorPort
    ) {
        this.registryService = registryService;
        this.bindingService = bindingService;
        this.currentActorPort = currentActorPort;
    }

    public record CreateMlModelRequest(
        @NotBlank String modelKey,
        @NotBlank String name,
        String description,
        @NotNull MlModelFormat format
    ) {
    }

    public record SaveBindingsRequest(@NotNull List<MlModelBinding> bindings) {
    }

    @PostMapping("/ml-models")
    ResponseEntity<MlModel> createModel(
        @Valid @RequestBody CreateMlModelRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        String actor = currentActorPort.resolveCurrentActor(actorHeader).actorId();
        MlModel created = registryService.createModel(
            new CreateModelCommand(req.modelKey(), req.name(), req.description(), req.format()),
            actor
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/ml-models")
    List<MlModel> listModels() {
        return registryService.listModels();
    }

    @GetMapping("/ml-models/{modelKey}")
    MlModel getModel(@PathVariable String modelKey) {
        return registryService.getModel(modelKey);
    }

    @PostMapping(value = "/ml-models/{modelKey}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<MlModelVersion> uploadVersion(
        @PathVariable String modelKey,
        @RequestPart("file") MultipartFile file,
        @RequestParam(value = "releaseNotes", required = false, defaultValue = "") String releaseNotes,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) throws IOException {
        String actor = currentActorPort.resolveCurrentActor(actorHeader).actorId();
        MlModelVersion saved = registryService.uploadVersion(
            modelKey,
            file.getOriginalFilename(),
            file.getBytes(),
            releaseNotes,
            actor
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/ml-models/{modelKey}/versions")
    List<MlModelVersion> listVersions(@PathVariable String modelKey) {
        return registryService.listVersions(modelKey);
    }

    @GetMapping("/ml-models/{modelKey}/versions/{version}")
    MlModelVersion getVersion(@PathVariable String modelKey, @PathVariable int version) {
        return registryService.getVersion(modelKey, version);
    }

    @GetMapping("/ml-models/{modelKey}/versions/{version}/artifact")
    ResponseEntity<byte[]> downloadArtifact(@PathVariable String modelKey, @PathVariable int version) {
        DownloadedArtifact artifact = registryService.downloadArtifact(modelKey, version);
        MediaType mediaType = artifact.version().format() == MlModelFormat.PMML
            ? MediaType.APPLICATION_XML
            : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
            .contentType(mediaType)
            .header("X-Artifact-Checksum-Sha256", artifact.version().checksumSha256())
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + modelKey + "-v" + version + "\"")
            .body(artifact.content());
    }

    @DeleteMapping("/ml-models/{modelKey}")
    MlModel deprecateModel(@PathVariable String modelKey) {
        return registryService.deprecateModel(modelKey);
    }

    @GetMapping("/engines/{engineKey}/ml-bindings")
    List<MlModelBinding> getNativeBindings(@PathVariable String engineKey) {
        return bindingService.getBindings("NATIVE", engineKey);
    }

    @PutMapping("/engines/{engineKey}/ml-bindings")
    List<MlModelBinding> saveNativeBindings(
        @PathVariable String engineKey,
        @Valid @RequestBody SaveBindingsRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return bindingService.saveBindings("NATIVE", engineKey, req.bindings(), currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }

    @GetMapping("/kie-engines/{engineKey}/ml-bindings")
    List<MlModelBinding> getKieBindings(@PathVariable String engineKey) {
        return bindingService.getBindings("APACHE_KIE_DMN", engineKey);
    }

    @PutMapping("/kie-engines/{engineKey}/ml-bindings")
    List<MlModelBinding> saveKieBindings(
        @PathVariable String engineKey,
        @Valid @RequestBody SaveBindingsRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return bindingService.saveBindings("APACHE_KIE_DMN", engineKey, req.bindings(), currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }
}
