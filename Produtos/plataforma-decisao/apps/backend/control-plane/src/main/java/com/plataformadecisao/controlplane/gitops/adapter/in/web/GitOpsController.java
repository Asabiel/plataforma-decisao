package com.plataformadecisao.controlplane.gitops.adapter.in.web;

import com.plataformadecisao.controlplane.gitops.application.service.GitOpsService;
import com.plataformadecisao.controlplane.gitops.application.service.GitOpsService.UpsertGitOpsConfigCommand;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsConfig;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsSyncRun;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsWebhookPayload;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/gitops")
public class GitOpsController {

    private final GitOpsService service;
    private final CurrentActorPort currentActorPort;
    private final JsonMapper jsonMapper;

    public GitOpsController(GitOpsService service, CurrentActorPort currentActorPort, JsonMapper jsonMapper) {
        this.service = service;
        this.currentActorPort = currentActorPort;
        this.jsonMapper = jsonMapper;
    }

    @PutMapping("/configs/{tenantId}")
    GitOpsConfig upsertConfig(
        @PathVariable String tenantId,
        @RequestBody UpsertGitOpsConfigCommand cmd,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return service.upsertConfig(tenantId, cmd, currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }

    @GetMapping("/configs/{tenantId}")
    GitOpsConfig getConfig(@PathVariable String tenantId) {
        return service.getConfig(tenantId);
    }

    @GetMapping("/sync-runs")
    List<GitOpsSyncRun> listSyncRuns(@RequestParam(defaultValue = "20") int limit) {
        return service.listSyncRuns(TenantContextHolder.currentId(), limit);
    }

    @PostMapping("/webhooks/{configId}")
    ResponseEntity<GitOpsSyncRun> handleWebhook(
        @PathVariable String configId,
        @RequestBody byte[] rawBody,
        @RequestHeader(value = "X-Hub-Signature-256", required = false) String signatureHeader
    ) {
        GitOpsWebhookPayload payload = jsonMapper.readValue(rawBody, GitOpsWebhookPayload.class);
        GitOpsSyncRun run = service.handleWebhook(configId, rawBody, signatureHeader, payload);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(run);
    }
}
