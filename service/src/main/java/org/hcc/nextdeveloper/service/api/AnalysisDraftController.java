package org.hcc.nextdeveloper.service.api;

import org.hcc.nextdeveloper.service.application.AnalysisDraftService;
import org.hcc.nextdeveloper.service.application.AnalysisDraftService.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{project}/analysis-requests/{request}/drafts")
public class AnalysisDraftController {
    private final AnalysisDraftService drafts;

    public AnalysisDraftController(AnalysisDraftService drafts) { this.drafts=drafts; }

    @PostMapping
    public ResponseEntity<Draft> save(@PathVariable String project,@PathVariable String request,
        @RequestBody DraftSubmission body,@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
            .body(drafts.save(project,request,body,jwt));
    }

    @GetMapping("/latest")
    public ResponseEntity<Draft> latest(@PathVariable String project,@PathVariable String request,@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(drafts.read(project,request,0,jwt));
    }

    @GetMapping("/{revision}")
    public ResponseEntity<Draft> read(@PathVariable String project,@PathVariable String request,
        @PathVariable int revision,@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(drafts.read(project,request,revision,jwt));
    }

    @PostMapping("/{revision}/review")
    public ResponseEntity<Draft> review(@PathVariable String project,@PathVariable String request,
        @PathVariable int revision,@RequestBody ReviewSubmission body,@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(drafts.review(project,request,revision,body,jwt));
    }
}
