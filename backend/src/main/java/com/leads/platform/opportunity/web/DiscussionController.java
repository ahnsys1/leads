package com.leads.platform.opportunity.web;

import com.leads.platform.opportunity.application.DiscussionApplicationService;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/discussions")
public class DiscussionController {
    private final DiscussionApplicationService service;

    public DiscussionController(DiscussionApplicationService service) {
        this.service = service;
    }

    @GetMapping("/{entityType}/status")
    public Map<String, Map<String, Object>> getStatus(@PathVariable String entityType,
                                                      @RequestParam(value = "ids", required = false) String ids) {
        List<String> list = (ids == null || ids.isBlank())
                ? List.of()
                : Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return service.getStatus(entityType, list);
    }

    @GetMapping("/{entityType}/{entityId}")
    public List<Map<String, Object>> listDiscussions(@PathVariable String entityType,
                                                     @PathVariable String entityId) {
        return service.listDiscussions(entityType, entityId);
    }

    @PostMapping("/{entityType}/{entityId}")
    public Map<String, Object> createDiscussion(@PathVariable String entityType,
                                                @PathVariable String entityId,
                                                @RequestBody Map<String, Object> body) {
        String title = body != null && body.get("title") != null ? String.valueOf(body.get("title")) : null;
        String message = body != null && body.get("message") != null ? String.valueOf(body.get("message")) : null;
        return service.createDiscussion(entityType, entityId, title, message);
    }

    @GetMapping("/threads/{discussionId}/messages")
    public List<Map<String, Object>> getMessages(@PathVariable String discussionId,
                                                 @RequestParam(value = "markRead", defaultValue = "true") boolean markRead) {
        return service.getMessages(discussionId, markRead);
    }

    @PostMapping("/threads/{discussionId}/messages")
    public Map<String, Object> postMessage(@PathVariable String discussionId,
                                           @RequestBody Map<String, Object> body) {
        String message = body != null && body.get("message") != null ? String.valueOf(body.get("message")) : null;
        return service.postMessage(discussionId, message);
    }

    @PostMapping("/threads/{discussionId}/read")
    public Map<String, Object> markRead(@PathVariable String discussionId) {
        return service.markRead(discussionId);
    }
}
