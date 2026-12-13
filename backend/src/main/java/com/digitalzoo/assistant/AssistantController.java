package com.digitalzoo.assistant;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@EnableConfigurationProperties(AssistantSettings.class)
public class AssistantController {
    public record Question(@NotNull UUID conversationId, @NotBlank @Size(max = 800) String question) {
        @Override public String toString() { return "Question[redacted]"; }
    }
    public record Exclusion(@NotBlank @Size(max = 160) String id, boolean excluded) { }
    private final ConversationService conversations;
    private final KnowledgeIndex index;
    private final AssistantSettings settings;
    private final AuditService audit;
    public AssistantController(ConversationService conversations, KnowledgeIndex index, AssistantSettings settings, AuditService audit) {
        this.conversations = conversations; this.index = index; this.settings = settings; this.audit = audit;
    }
    @GetMapping("/assistant/status") @PreAuthorize("hasAnyRole('VISITOR','ADMIN')")
    public Map<String, Object> status() { return Map.of("configured", settings.configured(), "indexStatus", index.status(), "languages", List.of("en", "hi", "kn")); }
    @PostMapping("/assistant/chat") @PreAuthorize("hasAnyRole('VISITOR','ADMIN')")
    public ResponseEntity<AnswerService.Answer> chat(@Valid @RequestBody Question question, @AuthenticationPrincipal CurrentUser user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(conversations.ask(user.id(), question.conversationId(), question.question()));
    }
    @DeleteMapping("/assistant/conversations/{id}") @PreAuthorize("hasAnyRole('VISITOR','ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) { conversations.clear(user.id(), id); }
    @GetMapping("/admin/assistant/knowledge") @PreAuthorize("hasRole('ADMIN') and hasAuthority('educational.write')")
    public Map<String, Object> knowledge() { return Map.of("configured", settings.configured(), "embeddingsConfigured", settings.embeddingsConfigured(), "status", index.status(), "documents", index.documents()); }
    @PostMapping("/admin/assistant/index") @PreAuthorize("hasRole('ADMIN') and hasAuthority('educational.write')")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> reindex(@AuthenticationPrincipal CurrentUser user) {
        index.request(); audit.record(user.id(), "ASSISTANT_INDEX_REQUESTED", "DOCUMENT", "ASSISTANT", "knowledge");
        return Map.of("status", "QUEUED");
    }
    @PostMapping("/admin/assistant/exclusion") @PreAuthorize("hasRole('ADMIN') and hasAuthority('educational.write')")
    public Map<String, String> exclusion(@Valid @RequestBody Exclusion body, @AuthenticationPrincipal CurrentUser user) {
        index.exclude(body.id(), body.excluded());
        audit.record(user.id(), body.excluded() ? "ASSISTANT_SOURCE_EXCLUDED" : "ASSISTANT_SOURCE_RESTORED", "DOCUMENT", "ASSISTANT", body.id());
        return Map.of("status", body.excluded() ? "EXCLUDED" : "QUEUED");
    }
}
